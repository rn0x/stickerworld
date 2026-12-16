#!/usr/bin/env node
/**
 * Sticker World library admin server (Node.js, zero dependencies).
 *
 * Serves a static public folder that the Android app reads:
 *
 *   /library/catalog.json
 *   /library/covers/<id>.png
 *   /stkpack/<id>.stkpack
 *
 * and a password-protected dashboard at /admin/ for uploading .stkpack
 * archives, choosing their category, deleting packs and changing the password.
 * Every change rewrites catalog.json atomically. Packs, covers and the catalog
 * are validated before they become visible.
 */

import http from "node:http";
import https from "node:https";
import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import zlib from "node:zlib";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DEFAULT_PUBLIC_DIR = path.join(__dirname, "public");
const DEFAULT_DATA_DIR = path.join(__dirname, "private");
const STATIC_DIR = path.join(__dirname, "static");
const SITE_DIR = path.join(__dirname, "site");

const CATALOG_SCHEMA = 1;
const CATEGORIES = ["FUNNY", "TEXT", "ISLAMIC", "LOVE", "OTHER"];
const MAX_UPLOAD_BYTES = 64 * 1024 * 1024;
const MAX_CATALOG_BYTES = 2 * 1024 * 1024;
const MAX_JSON_BODY = 16 * 1024;
const PASSWORD_MIN = 12;
const SESSION_TTL_MS = 12 * 3600 * 1000;
const SESSION_IDLE_MS = 2 * 3600 * 1000;
const LOGIN_WINDOW_MS = 15 * 60 * 1000;
const LOGIN_MAX_FAILURES = 5;

// Limits mirroring core/pack-format/PackArchive.kt.
const MAX_ENTRIES = 200;
const MAX_ENTRY_BYTES = 4 * 1024 * 1024;
const MAX_TOTAL_BYTES = 128 * 1024 * 1024;
const MAX_COMPRESSION_RATIO = 100;
const MAX_ENTRY_NAME_LENGTH = 128;
const ALLOWED_EXTENSIONS = new Set(["webp", "png", "opus", "m4a", "json", "txt", "sha256"]);
const PACK_SUFFIX = ".stkpack";
const LEGACY_PACK_SUFFIX = ".stkpack.zip";
const PACK_FORMAT = "stickerworld.pack";
const PACK_FORMAT_VERSION = 1;

const ID_RE = /^[a-z0-9][a-z0-9_-]{1,63}$/;
const PACK_FILE_RE = /^[a-z0-9][a-z0-9_-]{1,63}\.(webp|stkpack)$/;
const COVER_FILE_RE = /^[a-z0-9][a-z0-9_-]{1,63}\.png$/;
const SHA256_RE = /^[0-9a-f]{64}$/;
const FORBIDDEN_TEXT = new Set(["<", ">", "/", "\\", ":", "*", "?", '"', "|"]);
const COOKIE_NAME = "sw_admin";

const SECURITY_HEADERS = {
  "X-Content-Type-Options": "nosniff",
  "X-Frame-Options": "DENY",
  "Referrer-Policy": "no-referrer",
  "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
  "Cross-Origin-Opener-Policy": "same-origin",
  "Cross-Origin-Resource-Policy": "same-origin",
  // Ignored by browsers over plain HTTP; enforced once the app runs behind TLS.
  "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
};
const ADMIN_CSP =
  "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; " +
  "connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'";

class LibraryError extends Error {
  constructor(code, message = "", status = 400, extra = {}) {
    super(message || code);
    this.code = code;
    this.status = status;
    this.extra = extra;
  }
}

function utcNow() {
  return new Date().toISOString().replace(/\.\d{3}Z$/, "Z");
}

function sha256Hex(data) {
  return crypto.createHash("sha256").update(data).digest("hex");
}

function sha256File(filePath) {
  const hash = crypto.createHash("sha256");
  const fd = fs.openSync(filePath, "r");
  try {
    const buffer = Buffer.allocUnsafe(128 * 1024);
    while (true) {
      const read = fs.readSync(fd, buffer, 0, buffer.length, null);
      if (read <= 0) break;
      hash.update(buffer.subarray(0, read));
    }
  } finally {
    fs.closeSync(fd);
  }
  return hash.digest("hex");
}

function atomicWriteBytes(destination, data, mode = 0o644) {
  fs.mkdirSync(path.dirname(destination), { recursive: true });
  const temp = path.join(
    path.dirname(destination),
    `.${path.basename(destination)}.${crypto.randomBytes(6).toString("hex")}.tmp`,
  );
  const fd = fs.openSync(temp, "w", mode);
  try {
    fs.writeFileSync(fd, data);
    fs.fsyncSync(fd);
  } finally {
    fs.closeSync(fd);
  }
  try {
    if (process.platform !== "win32") fs.chmodSync(temp, mode);
    fs.renameSync(temp, destination);
  } catch (error) {
    try {
      fs.unlinkSync(temp);
    } catch {
      // ignore cleanup failure
    }
    throw error;
  }
}

function slugify(value) {
  const normalized = value
    .toLowerCase()
    .split("")
    .filter((ch) => ch.charCodeAt(0) < 128 && /[a-z0-9_-]/.test(ch))
    .join("");
  const slug = normalized
    .replace(/[^a-z0-9_-]+/g, "-")
    .replace(/-{2,}/g, "-")
    .replace(/^[-_]+|[-_]+$/g, "");
  return slug.slice(0, 64);
}

function cleanText(value) {
  return value.trim().replace(/\s+/g, " ");
}

function stripPackExtension(filename) {
  if (typeof filename !== "string") return null;
  const lower = filename.toLowerCase();
  if (lower.endsWith(LEGACY_PACK_SUFFIX)) return filename.slice(0, -LEGACY_PACK_SUFFIX.length);
  if (lower.endsWith(PACK_SUFFIX)) return filename.slice(0, -PACK_SUFFIX.length);
  return null;
}

function isPackFilename(filename) {
  return stripPackExtension(filename) !== null;
}

function isValidText(value, maxLength) {
  const cleaned = cleanText(value);
  if (!cleaned || cleaned.length > maxLength) return false;
  for (const ch of cleaned) {
    const code = ch.codePointAt(0);
    if (code < 0x20 || code === 0x7f || FORBIDDEN_TEXT.has(ch)) return false;
  }
  return true;
}

// ---------------------------------------------------------------------------
// Password hashing (scrypt, compatible with the previous admin.json format)
// ---------------------------------------------------------------------------

const SCRYPT_OPTIONS = { N: 2 ** 15, r: 8, p: 1, maxmem: 64 * 1024 * 1024 };

function hashPassword(password) {
  if (password.length < PASSWORD_MIN) {
    throw new Error(`password must be at least ${PASSWORD_MIN} characters`);
  }
  const salt = crypto.randomBytes(16);
  const digest = crypto.scryptSync(password, salt, 32, SCRYPT_OPTIONS);
  return {
    algo: "scrypt",
    n: SCRYPT_OPTIONS.N,
    r: SCRYPT_OPTIONS.r,
    p: SCRYPT_OPTIONS.p,
    salt: salt.toString("base64"),
    hash: digest.toString("base64"),
    updatedAt: utcNow(),
  };
}

function verifyPassword(password, record) {
  try {
    if (!record || record.algo !== "scrypt") return false;
    const salt = Buffer.from(record.salt, "base64");
    const expected = Buffer.from(record.hash, "base64");
    const actual = crypto.scryptSync(password, salt, expected.length, {
      N: Number(record.n),
      r: Number(record.r),
      p: Number(record.p),
      maxmem: 64 * 1024 * 1024,
    });
    return actual.length === expected.length && crypto.timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}

// ---------------------------------------------------------------------------
// STKPACK validation (ZIP reader + schema checks without external packages)
// ---------------------------------------------------------------------------

function validateEntryName(name) {
  if (!name || name.length > MAX_ENTRY_NAME_LENGTH) return false;
  if (name.startsWith("/") || name.includes("\\") || name.includes("\0") || name.includes(":")) return false;
  const segments = name.split("/");
  if (segments.some((segment) => segment === "" || segment === "." || segment === "..")) return false;
  const dot = name.lastIndexOf(".");
  const extension = dot >= 0 ? name.slice(dot + 1).toLowerCase() : "";
  return ALLOWED_EXTENSIONS.has(extension);
}

function readZipEntries(filePath) {
  const buffer = fs.readFileSync(filePath);
  if (buffer.length > MAX_UPLOAD_BYTES) {
    throw new LibraryError("pack_too_large", "File is too large", 413);
  }
  const minPos = Math.max(0, buffer.length - 22 - 65535);
  let eocd = -1;
  for (let i = buffer.length - 22; i >= minPos; i--) {
    if (buffer.readUInt32LE(i) === 0x06054b50) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) throw new LibraryError("invalid_pack", "The file is not a valid ZIP archive");
  const diskNumber = buffer.readUInt16LE(eocd + 4);
  const cdDisk = buffer.readUInt16LE(eocd + 6);
  const totalEntries = buffer.readUInt16LE(eocd + 10);
  const cdSize = buffer.readUInt32LE(eocd + 12);
  const cdOffset = buffer.readUInt32LE(eocd + 16);
  if (diskNumber !== 0 || cdDisk !== 0) throw new LibraryError("invalid_pack", "Multi-disk archives are not allowed");
  if (totalEntries > 10000 || cdOffset + cdSize > eocd) {
    throw new LibraryError("invalid_pack", "Malformed ZIP central directory");
  }

  const entries = new Map();
  const seen = new Set();
  let p = cdOffset;
  let fileCount = 0;
  let totalBytes = 0;
  for (let index = 0; index < totalEntries; index++) {
    if (p + 46 > buffer.length || buffer.readUInt32LE(p) !== 0x02014b50) {
      throw new LibraryError("invalid_pack", "Malformed ZIP central directory");
    }
    const flags = buffer.readUInt16LE(p + 8);
    const method = buffer.readUInt16LE(p + 10);
    const compSize = buffer.readUInt32LE(p + 20);
    const uncompSize = buffer.readUInt32LE(p + 24);
    const nameLen = buffer.readUInt16LE(p + 28);
    const extraLen = buffer.readUInt16LE(p + 30);
    const commentLen = buffer.readUInt16LE(p + 32);
    const localOffset = buffer.readUInt32LE(p + 42);
    if (p + 46 + nameLen > buffer.length) throw new LibraryError("invalid_pack", "Malformed ZIP entry");
    const name = buffer.subarray(p + 46, p + 46 + nameLen).toString("utf8");
    p += 46 + nameLen + extraLen + commentLen;
    if (name.endsWith("/")) continue;
    fileCount += 1;
    if (fileCount > MAX_ENTRIES) throw new LibraryError("invalid_pack", "Too many archive entries");
    if (!validateEntryName(name)) throw new LibraryError("invalid_pack", `Illegal entry name: ${name}`);
    if (flags & 0x1 || flags & 0x40) throw new LibraryError("invalid_pack", "Encrypted entries are not allowed");
    const lowered = name.toLowerCase();
    if (seen.has(lowered)) throw new LibraryError("invalid_pack", `Duplicate entry: ${name}`);
    seen.add(lowered);
    if (uncompSize > MAX_ENTRY_BYTES) throw new LibraryError("invalid_pack", `Entry too large: ${name}`);
    if (uncompSize > 64 * 1024 && compSize > 0 && uncompSize / compSize > MAX_COMPRESSION_RATIO) {
      throw new LibraryError("invalid_pack", `Suspicious compression ratio: ${name}`);
    }
    if (localOffset + 30 > buffer.length || buffer.readUInt32LE(localOffset) !== 0x04034b50) {
      throw new LibraryError("invalid_pack", "Malformed ZIP local header");
    }
    const localNameLen = buffer.readUInt16LE(localOffset + 26);
    const localExtraLen = buffer.readUInt16LE(localOffset + 28);
    const dataStart = localOffset + 30 + localNameLen + localExtraLen;
    if (dataStart + compSize > buffer.length) throw new LibraryError("invalid_pack", "Truncated ZIP entry");
    const compressed = buffer.subarray(dataStart, dataStart + compSize);
    let data;
    if (method === 0) {
      data = Buffer.from(compressed);
    } else if (method === 8) {
      try {
        data = zlib.inflateRawSync(compressed, { maxOutputLength: MAX_ENTRY_BYTES + 1 });
      } catch {
        throw new LibraryError("invalid_pack", `Cannot decompress entry: ${name}`);
      }
    } else {
      throw new LibraryError("invalid_pack", `Unsupported compression method for: ${name}`);
    }
    if (data.length > MAX_ENTRY_BYTES) throw new LibraryError("invalid_pack", `Entry too large: ${name}`);
    totalBytes += data.length;
    if (totalBytes > MAX_TOTAL_BYTES) throw new LibraryError("invalid_pack", "Archive expands beyond the size limit");
    entries.set(name, data);
  }
  return entries;
}

function validateStkpack(filePath) {
  const entries = readZipEntries(filePath);
  const manifestBytes = entries.get("manifest.json");
  const checksumBytes = entries.get("checksums.sha256");
  if (!manifestBytes) throw new LibraryError("invalid_pack", "manifest.json is missing");
  if (!checksumBytes) throw new LibraryError("invalid_pack", "checksums.sha256 is missing");

  const expected = new Map();
  for (const line of checksumBytes.toString("utf8").split(/\r?\n/)) {
    if (!line.trim()) continue;
    const match = line.trim().match(/^(\S+)\s+(.+)$/);
    if (!match) throw new LibraryError("invalid_pack", "Malformed checksums.sha256");
    expected.set(match[2], match[1].toLowerCase());
  }
  const files = [...entries.keys()].filter((name) => name !== "checksums.sha256");
  if (expected.size !== files.length) throw new LibraryError("invalid_pack", "Checksums do not match archive files");
  for (const name of files) {
    if (expected.get(name) !== sha256Hex(entries.get(name))) {
      throw new LibraryError("invalid_pack", `Checksum mismatch: ${name}`);
    }
  }

  let manifest;
  try {
    manifest = JSON.parse(manifestBytes.toString("utf8"));
  } catch {
    throw new LibraryError("invalid_pack", "manifest.json is malformed");
  }
  if (!manifest || typeof manifest !== "object" || Array.isArray(manifest)) {
    throw new LibraryError("invalid_pack", "manifest.json is malformed");
  }
  // Exports from app versions <= 1.1.1 relied on Kotlin defaults and omitted
  // these two fields. Treat a missing value as format v1; an explicit other
  // format or version is still rejected.
  const format = manifest.format === undefined ? PACK_FORMAT : manifest.format;
  const formatVersion = manifest.formatVersion === undefined ? PACK_FORMAT_VERSION : manifest.formatVersion;
  if (format !== PACK_FORMAT) throw new LibraryError("invalid_pack", "Unsupported pack format");
  if (formatVersion !== PACK_FORMAT_VERSION) {
    throw new LibraryError("invalid_pack", "Unsupported pack format version");
  }

  let name = manifest.name;
  let publisher = manifest.publisher;
  const animated = manifest.animated;
  const tray = manifest.tray;
  const stickers = manifest.stickers;
  if (typeof name !== "string" || !isValidText(name, 64)) throw new LibraryError("invalid_pack", "Invalid pack name");
  if (typeof publisher !== "string") publisher = "Sticker World";
  if (!isValidText(publisher, 64)) throw new LibraryError("invalid_pack", "Invalid publisher name");
  if (typeof animated !== "boolean") throw new LibraryError("invalid_pack", "Invalid animated flag");
  if (typeof tray !== "string" || !entries.has(tray)) throw new LibraryError("invalid_pack", "Pack icon is missing");
  if (!Array.isArray(stickers) || stickers.length < 3 || stickers.length > 30) {
    throw new LibraryError("invalid_pack", "A pack must contain 3 to 30 stickers");
  }

  const trayBytes = entries.get(tray);
  if (trayBytes.length > 50 * 1024) throw new LibraryError("invalid_pack", "Pack icon is too large");
  const pngSignature = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  if (
    trayBytes.length < 24 ||
    !trayBytes.subarray(0, 8).equals(pngSignature) ||
    trayBytes.subarray(12, 16).toString("latin1") !== "IHDR" ||
    trayBytes.readUInt32BE(16) !== 96 ||
    trayBytes.readUInt32BE(20) !== 96
  ) {
    throw new LibraryError("invalid_pack", "Pack icon must be a 96x96 PNG");
  }

  let hasSound = false;
  for (const sticker of stickers) {
    if (!sticker || typeof sticker !== "object") throw new LibraryError("invalid_pack", "Malformed sticker entry");
    const stickerFile = sticker.file;
    if (typeof stickerFile !== "string" || !entries.has(stickerFile)) {
      throw new LibraryError("invalid_pack", "Sticker file is missing");
    }
    const data = entries.get(stickerFile);
    if (data.length < 12 || data.toString("latin1", 0, 4) !== "RIFF" || data.toString("latin1", 8, 12) !== "WEBP") {
      throw new LibraryError("invalid_pack", "Sticker is not WebP");
    }
    if (typeof sticker.sha256 !== "string" || sticker.sha256.toLowerCase() !== sha256Hex(data)) {
      throw new LibraryError("invalid_pack", "Sticker checksum mismatch");
    }
    if (sticker.width !== 512 || sticker.height !== 512) {
      throw new LibraryError("invalid_pack", "Stickers must be 512x512");
    }
    const limit = animated ? 500 * 1024 : 100 * 1024;
    if (data.length > limit) throw new LibraryError("invalid_pack", "Sticker exceeds the size limit");
    const frameCount = sticker.frameCount ?? 1;
    if (!Number.isInteger(frameCount) || frameCount < 1) throw new LibraryError("invalid_pack", "Invalid frame count");
    if (animated && frameCount < 2) throw new LibraryError("invalid_pack", "Animated pack contains a still sticker");
    if (!animated && frameCount !== 1) throw new LibraryError("invalid_pack", "Static pack contains an animation");
    const duration = sticker.durationMs ?? 0;
    if (typeof duration !== "number" || !Number.isFinite(duration) || duration < 0 || duration > 10000) {
      throw new LibraryError("invalid_pack", "Sticker duration exceeds 10 seconds");
    }
    const emojis = sticker.emoji ?? [];
    if (!Array.isArray(emojis) || emojis.length > 3) throw new LibraryError("invalid_pack", "Too many emojis on a sticker");
    const sound = sticker.sound ?? null;
    if (sound !== null) {
      if (typeof sound !== "string" || !entries.has(sound)) throw new LibraryError("invalid_pack", "Sticker sound file is missing");
      const soundBytes = entries.get(sound);
      if (soundBytes.length > 1024 * 1024) throw new LibraryError("invalid_pack", "Sticker sound exceeds 1 MB");
      if (soundBytes.toString("latin1", 0, 4) !== "OggS") throw new LibraryError("invalid_pack", "Sticker sound must be Ogg Opus");
      hasSound = true;
    }
  }
  return { manifest, hasSound, trayBytes };
}

// ---------------------------------------------------------------------------
// Library store
// ---------------------------------------------------------------------------

class LibraryStore {
  constructor(publicDir, dataDir) {
    this.publicDir = publicDir;
    this.dataDir = dataDir;
    this.privateDir = dataDir;
    this.tmpDir = path.join(dataDir, "tmp");
    this.catalogPath = path.join(this.publicDir, "library", "catalog.json");
    this.coversDir = path.join(this.publicDir, "library", "covers");
    this.packsDir = path.join(this.publicDir, "stkpack");
    this.auditPath = path.join(this.privateDir, "audit.log");
    for (const dir of [path.dirname(this.catalogPath), this.coversDir, this.packsDir, this.privateDir, this.tmpDir]) {
      fs.mkdirSync(dir, { recursive: true });
    }
    if (process.platform !== "win32") {
      try {
        fs.chmodSync(this.privateDir, 0o700);
      } catch {
        // best effort
      }
    }
    this.packs = [];
    this.queue = Promise.resolve();
    this.loadOrCreateCatalog();
  }

  withLock(task) {
    const run = this.queue.then(task, task);
    this.queue = run.then(
      () => undefined,
      () => undefined,
    );
    return run;
  }

  loadOrCreateCatalog() {
    if (fs.existsSync(this.catalogPath)) {
      try {
        const data = JSON.parse(fs.readFileSync(this.catalogPath, "utf8"));
        if (data && data.schema === CATALOG_SCHEMA && Array.isArray(data.packs)) {
          this.packs = data.packs.filter((entry) => entry && typeof entry === "object");
          return;
        }
      } catch {
        // rebuild an empty catalog below
      }
    }
    this.packs = [];
    this.writeCatalog();
  }

  catalogBytes() {
    const payload = {
      schema: CATALOG_SCHEMA,
      updatedAt: utcNow(),
      categories: [...CATEGORIES],
      packs: [...this.packs].sort((a, b) => {
        const byName = String(a.name ?? "").toLowerCase().localeCompare(String(b.name ?? "").toLowerCase());
        return byName !== 0 ? byName : String(a.id ?? "").localeCompare(String(b.id ?? ""));
      }),
    };
    return Buffer.from(`${JSON.stringify(payload)}\n`, "utf8");
  }

  writeCatalog() {
    atomicWriteBytes(this.catalogPath, this.catalogBytes());
  }

  audit(action, packId, ip, outcome = "ok") {
    try {
      fs.mkdirSync(this.privateDir, { recursive: true });
      fs.appendFileSync(
        this.auditPath,
        `${JSON.stringify({ ts: utcNow(), action, packId, ip, outcome })}\n`,
        "utf8",
      );
    } catch {
      // audit logging must never break the request
    }
  }

  getPack(packId) {
    return this.packs.find((pack) => pack.id === packId) || null;
  }

  listPacks() {
    return [...this.packs]
      .sort((a, b) => String(a.name ?? "").toLowerCase().localeCompare(String(b.name ?? "").toLowerCase()))
      .map((pack) => ({ ...pack }));
  }

  uniqueImportId(filename, manifest, digest) {
    let candidate = slugify(stripPackExtension(path.basename(filename)) ?? "");
    if (!candidate || candidate.length < 2) candidate = slugify(String(manifest.identifier ?? ""));
    if (!candidate || candidate.length < 2) candidate = `pack-${digest.slice(0, 8)}`;
    if (!ID_RE.test(candidate)) candidate = `pack-${digest.slice(0, 8)}`;
    return candidate;
  }

  async importFile(sourcePath, { filename, category, replace = false, packId = null, version = null, ip = "-" }) {
    if (category !== null && category !== undefined && !CATEGORIES.includes(category)) {
      throw new LibraryError("invalid_category", "Unknown category");
    }
    if (packId !== null && packId !== undefined && !ID_RE.test(packId)) {
      throw new LibraryError("invalid_id", "Invalid pack id");
    }
    const filenameStem = stripPackExtension(filename);
    if (!filename || filenameStem === null || filenameStem.trim().length === 0) {
      throw new LibraryError("invalid_pack", "Only .stkpack files are accepted");
    }
    if (filename.length > 160) throw new LibraryError("invalid_pack", "File name is too long");
    const size = fs.statSync(sourcePath).size;
    if (size <= 0 || size > MAX_UPLOAD_BYTES) throw new LibraryError("pack_too_large", "File is too large", 413);

    const validated = validateStkpack(sourcePath);
    const manifest = validated.manifest;
    const digest = sha256File(sourcePath);
    const name = cleanText(manifest.name);
    const publisher = cleanText(manifest.publisher || "Sticker World");
    const animated = Boolean(manifest.animated);
    const stickerCount = manifest.stickers.length;

    return this.withLock(() => {
      let existing = null;
      if (packId !== null && packId !== undefined) {
        existing = this.getPack(packId);
        if (existing && !replace) {
          throw new LibraryError("exists", "A pack with this id already exists", 409, { existingId: packId });
        }
      } else {
        packId = this.uniqueImportId(filename, manifest, digest);
        existing = this.getPack(packId);
        if (existing && !replace) {
          throw new LibraryError("exists", "A pack with this id already exists", 409, { existingId: packId });
        }
      }

      let resolvedCategory = category ?? null;
      if (resolvedCategory === null) resolvedCategory = existing?.category ?? "FUNNY";
      let resolvedVersion = version;
      if (resolvedVersion === null || resolvedVersion === undefined) {
        resolvedVersion = existing ? Number(existing.version || 0) + 1 : 1;
      }
      if (!Number.isInteger(resolvedVersion) || resolvedVersion < 1) {
        throw new LibraryError("invalid_version", "Version must be positive");
      }

      const entry = {
        id: packId,
        version: resolvedVersion,
        name,
        publisher,
        category: resolvedCategory,
        animated,
        hasSound: validated.hasSound,
        stickerCount,
        bytes: size,
        cover: `library/covers/${packId}.png`,
        file: `stkpack/${packId}.stkpack`,
        sha256: digest,
      };

      const destinationPack = path.join(this.packsDir, `${packId}.stkpack`);
      const destinationCover = path.join(this.coversDir, `${packId}.png`);
      const stagedPack = path.join(this.tmpDir, `pack-${crypto.randomBytes(8).toString("hex")}.tmp`);
      const stagedCover = path.join(this.tmpDir, `cover-${crypto.randomBytes(8).toString("hex")}.tmp`);
      const backupPack = path.join(this.tmpDir, `backup-${crypto.randomBytes(8).toString("hex")}.stkpack`);
      const backupCover = path.join(this.tmpDir, `backup-${crypto.randomBytes(8).toString("hex")}.png`);
      const hadPack = fs.existsSync(destinationPack);
      const hadCover = fs.existsSync(destinationCover);
      try {
        fs.copyFileSync(sourcePath, stagedPack);
        fs.writeFileSync(stagedCover, validated.trayBytes);
        if (hadPack) fs.copyFileSync(destinationPack, backupPack);
        if (hadCover) fs.copyFileSync(destinationCover, backupCover);
        fs.renameSync(stagedPack, destinationPack);
        fs.renameSync(stagedCover, destinationCover);
        const previous = this.packs;
        this.packs = [...this.packs.filter((pack) => pack.id !== packId), entry];
        try {
          this.writeCatalog();
        } catch (error) {
          this.packs = previous;
          if (hadPack) fs.renameSync(backupPack, destinationPack);
          else fs.rmSync(destinationPack, { force: true });
          if (hadCover) fs.renameSync(backupCover, destinationCover);
          else fs.rmSync(destinationCover, { force: true });
          throw error;
        }
        this.audit(existing ? "replace" : "upload", packId, ip);
        return entry;
      } finally {
        for (const leftover of [stagedPack, stagedCover, backupPack, backupCover]) {
          try {
            fs.rmSync(leftover, { force: true });
          } catch {
            // ignore cleanup failure
          }
        }
      }
    });
  }

  async updateCategory(packId, category, ip = "-") {
    if (!CATEGORIES.includes(category)) throw new LibraryError("invalid_category", "Unknown category");
    return this.withLock(() => {
      const pack = this.getPack(packId);
      if (!pack) throw new LibraryError("not_found", "Pack not found", 404);
      const updated = { ...pack, category };
      const previous = this.packs;
      this.packs = this.packs.map((entry) => (entry.id === packId ? updated : entry));
      try {
        this.writeCatalog();
      } catch (error) {
        this.packs = previous;
        throw error;
      }
      this.audit("category", packId, ip);
      return updated;
    });
  }

  async deletePack(packId, ip = "-") {
    return this.withLock(() => {
      const pack = this.getPack(packId);
      if (!pack) throw new LibraryError("not_found", "Pack not found", 404);
      const previous = this.packs;
      this.packs = this.packs.filter((entry) => entry.id !== packId);
      try {
        this.writeCatalog();
      } catch (error) {
        this.packs = previous;
        throw error;
      }
      fs.rmSync(path.join(this.packsDir, `${packId}.stkpack`), { force: true });
      fs.rmSync(path.join(this.coversDir, `${packId}.png`), { force: true });
      this.audit("delete", packId, ip);
    });
  }
}

// ---------------------------------------------------------------------------
// Sessions and login rate limiting
// ---------------------------------------------------------------------------

class Sessions {
  constructor() {
    this.map = new Map();
  }

  purge() {
    const now = Date.now();
    for (const [token, session] of this.map) {
      if (now - session.created > SESSION_TTL_MS || now - session.lastSeen > SESSION_IDLE_MS) {
        this.map.delete(token);
      }
    }
  }

  create() {
    const session = {
      token: crypto.randomBytes(32).toString("base64url"),
      csrf: crypto.randomBytes(24).toString("base64url"),
      created: Date.now(),
      lastSeen: Date.now(),
    };
    this.purge();
    this.map.set(session.token, session);
    return session;
  }

  get(token) {
    if (!token) return null;
    this.purge();
    const session = this.map.get(token);
    if (!session) return null;
    session.lastSeen = Date.now();
    return session;
  }

  revoke(token) {
    if (token) this.map.delete(token);
  }

  revokeOthers(keepToken) {
    for (const token of [...this.map.keys()]) {
      if (token !== keepToken) this.map.delete(token);
    }
  }
}

class LoginLimiter {
  constructor() {
    this.failures = new Map();
  }

  prune(ip) {
    const cutoff = Date.now() - LOGIN_WINDOW_MS;
    const bucket = (this.failures.get(ip) || []).filter((time) => time >= cutoff);
    if (bucket.length) this.failures.set(ip, bucket);
    else this.failures.delete(ip);
    return bucket;
  }

  isBlocked(ip) {
    return this.prune(ip).length >= LOGIN_MAX_FAILURES;
  }

  recordFailure(ip) {
    const bucket = this.prune(ip);
    bucket.push(Date.now());
    this.failures.set(ip, bucket);
  }

  clear(ip) {
    this.failures.delete(ip);
  }
}

// ---------------------------------------------------------------------------
// HTTP helpers
// ---------------------------------------------------------------------------

function baseHeaders(extra = {}, { admin = false, noStore = true } = {}) {
  const headers = { ...SECURITY_HEADERS, ...extra };
  if (admin) headers["Content-Security-Policy"] = ADMIN_CSP;
  if (noStore) headers["Cache-Control"] = "no-store";
  return headers;
}

function cookieValue(req, name) {
  const raw = req.headers.cookie || "";
  for (const part of raw.split(";")) {
    const eq = part.indexOf("=");
    if (eq < 0) continue;
    if (part.slice(0, eq).trim() === name) return part.slice(eq + 1).trim();
  }
  return null;
}

function isHttps(req) {
  return String(req.headers["x-forwarded-proto"] || "").toLowerCase() === "https" || Boolean(req.socket.encrypted);
}

function clientIp(req) {
  const peer = req.socket.remoteAddress || "";
  if (peer === "127.0.0.1" || peer === "::1" || peer === "::ffff:127.0.0.1") {
    const forwarded = req.headers["cf-connecting-ip"];
    if (forwarded) return String(forwarded).trim().slice(0, 64);
  }
  return peer;
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const lengthHeader = req.headers["content-length"];
    if (lengthHeader === undefined) {
      reject(new LibraryError("bad_request", "Content-Length required", 400));
      return;
    }
    const length = Number(lengthHeader);
    if (!Number.isInteger(length) || length < 0 || length > MAX_JSON_BODY) {
      reject(new LibraryError("bad_request", "Request body too large", 413));
      return;
    }
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_JSON_BODY) {
        reject(new LibraryError("bad_request", "Request body too large", 413));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        const payload = JSON.parse(Buffer.concat(chunks).toString("utf8"));
        if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
          reject(new LibraryError("bad_request", "JSON object expected", 400));
          return;
        }
        resolve(payload);
      } catch {
        reject(new LibraryError("bad_request", "Invalid JSON", 400));
      }
    });
    req.on("error", () => reject(new LibraryError("bad_request", "Incomplete request body", 400)));
  });
}

function sendBytes(req, res, status, body, contentType, options = {}) {
  if (res.writableEnded) return;
  const headers = baseHeaders(
    {
      "Content-Type": contentType,
      "Content-Length": String(body.length),
      ...(options.extraHeaders || {}),
    },
    { admin: Boolean(options.admin), noStore: options.noStore !== false },
  );
  if (options.closeConnection) headers.Connection = "close";
  res.writeHead(status, headers);
  if (req.method === "HEAD" || !body.length) {
    res.end();
  } else {
    res.end(body);
  }
}

function sendJson(req, res, status, payload, options = {}) {
  const body = Buffer.from(JSON.stringify(payload), "utf8");
  sendBytes(req, res, status, body, "application/json; charset=utf-8", options);
}

function sendError(req, res, error) {
  const status = error instanceof LibraryError ? error.status : 500;
  const code = error instanceof LibraryError ? error.code : "server_error";
  const message = error instanceof LibraryError ? error.message : "Unexpected server error";
  const extra = error instanceof LibraryError ? error.extra : {};
  const body = Buffer.from(JSON.stringify({ error: message || code, code, ...extra }), "utf8");
  sendBytes(req, res, status, body, "application/json; charset=utf-8", { closeConnection: true });
  if (!req.complete) {
    try {
      req.destroy();
    } catch {
      // ignore
    }
  }
}

function checkOrigin(req) {
  const origin = req.headers.origin;
  if (!origin) return;
  let parsed;
  try {
    parsed = new URL(origin);
  } catch {
    throw new LibraryError("forbidden", "Cross-origin request denied", 403);
  }
  if (!["http:", "https:"].includes(parsed.protocol) || parsed.host !== req.headers.host) {
    throw new LibraryError("forbidden", "Cross-origin request denied", 403);
  }
}

const MIME_BY_EXT = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".png": "image/png",
  ".webp": "image/webp",
  ".svg": "image/svg+xml",
  ".ico": "image/x-icon",
  ".woff2": "font/woff2",
  ".txt": "text/plain; charset=utf-8",
};

function wantsHtml(req) {
  return String(req.headers.accept || "").toLowerCase().includes("text/html");
}

function sendNotFound(req, res, { closeConnection = false } = {}) {
  if ((req.method === "GET" || req.method === "HEAD") && wantsHtml(req)) {
    try {
      const page = fs.readFileSync(path.join(SITE_DIR, "404.html"));
      sendBytes(req, res, 404, page, "text/html; charset=utf-8", { closeConnection });
      return;
    } catch {
      // fall through to JSON 404
    }
  }
  const body = Buffer.from(JSON.stringify({ error: "Not found", code: "not_found" }), "utf8");
  sendBytes(req, res, 404, body, "application/json; charset=utf-8", { closeConnection });
}

function parseRangeHeader(header, size) {
  if (!header) return null;
  const match = /^bytes=(\d*)-(\d*)$/.exec(String(header).trim());
  if (!match) return "invalid";
  const [, rawStart, rawEnd] = match;
  if (rawStart === "" && rawEnd === "") return "invalid";
  let start;
  let end;
  if (rawStart === "") {
    const suffix = Number(rawEnd);
    if (!Number.isSafeInteger(suffix) || suffix <= 0) return "invalid";
    start = Math.max(0, size - suffix);
    end = size - 1;
  } else {
    start = Number(rawStart);
    end = rawEnd === "" ? size - 1 : Number(rawEnd);
  }
  if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end) || start < 0 || end < start || start >= size) {
    return "invalid";
  }
  return { start, end: Math.min(end, size - 1) };
}

function streamFile(req, res, filePath, contentType, { immutable = false, maxAgeSeconds = 0, extraHeaders = {} } = {}) {
  return new Promise((resolve) => {
    let stat;
    try {
      stat = fs.statSync(filePath);
      if (!stat.isFile()) throw new Error("missing");
    } catch {
      sendNotFound(req, res, { closeConnection: true });
      resolve();
      return;
    }
    const cacheControl = immutable
      ? "public, max-age=31536000, immutable"
      : maxAgeSeconds > 0
        ? `public, max-age=${maxAgeSeconds}`
        : "no-cache";
    const common = {
      "Content-Type": contentType,
      "Accept-Ranges": "bytes",
      "Cache-Control": cacheControl,
      ...extraHeaders,
    };
    const rangeHeader = req.headers.range;
    if (rangeHeader) {
      const range = parseRangeHeader(rangeHeader, stat.size);
      if (range === "invalid") {
        res.writeHead(
          416,
          baseHeaders(
            { ...common, "Content-Range": `bytes */${stat.size}`, "Content-Length": "0", "Cache-Control": "no-store" },
            { noStore: false },
          ),
        );
        res.end();
        resolve();
        return;
      }
      const length = range.end - range.start + 1;
      res.writeHead(
        206,
        baseHeaders(
          {
            ...common,
            "Content-Range": `bytes ${range.start}-${range.end}/${stat.size}`,
            "Content-Length": String(length),
          },
          { noStore: false },
        ),
      );
      if (req.method === "HEAD") {
        res.end();
        resolve();
        return;
      }
      const partial = fs.createReadStream(filePath, { start: range.start, end: range.end });
      partial.on("error", () => {
        res.destroy();
        resolve();
      });
      res.on("close", resolve);
      partial.pipe(res);
      return;
    }
    res.writeHead(200, baseHeaders({ ...common, "Content-Length": String(stat.size) }, { noStore: false }));
    if (req.method === "HEAD") {
      res.end();
      resolve();
      return;
    }
    const stream = fs.createReadStream(filePath);
    stream.on("error", () => {
      res.destroy();
      resolve();
    });
    res.on("close", resolve);
    stream.pipe(res);
  });
}

function serveStaticAdmin(req, res, pathname) {
  const assets = {
    "/admin": { file: "admin.html", type: "text/html; charset=utf-8", admin: true },
    "/admin/": { file: "admin.html", type: "text/html; charset=utf-8", admin: true },
    "/admin/admin.css": { file: "admin.css", type: "text/css; charset=utf-8", admin: false },
    "/admin/admin.js": { file: "admin.js", type: "text/javascript; charset=utf-8", admin: false },
  };
  const asset = assets[pathname];
  if (!asset) return false;
  let body;
  try {
    body = fs.readFileSync(path.join(STATIC_DIR, asset.file));
  } catch {
    sendJson(req, res, 404, { error: "Not found", code: "not_found" }, { closeConnection: true });
    return true;
  }
  sendBytes(req, res, 200, body, asset.type, { admin: asset.admin });
  return true;
}

// ---------------------------------------------------------------------------
// App handler
// ---------------------------------------------------------------------------

function createApp(store, { authRecord, logRequests = false }) {
  const sessions = new Sessions();
  const limiter = new LoginLimiter();
  const verifyAdminPassword = (password) => verifyPassword(password, authRecord);

  const requireAuth = (req, { csrf = false } = {}) => {
    const session = sessions.get(cookieValue(req, COOKIE_NAME));
    if (!session) throw new LibraryError("unauthorized", "Authentication required", 401);
    if (csrf) {
      const token = String(req.headers["x-csrf-token"] || "");
      const a = Buffer.from(token);
      const b = Buffer.from(session.csrf);
      if (!a.length || a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
        throw new LibraryError("csrf", "Invalid CSRF token", 403);
      }
    }
    return session;
  };

  function serveSite(req, res, pathname) {
    if (pathname === "/") {
      streamFile(req, res, path.join(SITE_DIR, "index.html"), "text/html; charset=utf-8");
      return true;
    }
    if (pathname === "/site" || pathname === "/site/") {
      res.writeHead(302, baseHeaders({ Location: "/", "Content-Length": "0" }));
      res.end();
      return true;
    }
    if (pathname.startsWith("/site/")) {
      const relative = pathname.slice("/site/".length);
      if (!/^[A-Za-z0-9._/-]+$/.test(relative) || relative.includes("..")) {
        return false;
      }
      const target = path.resolve(SITE_DIR, relative);
      if (!target.startsWith(SITE_DIR + path.sep)) return false;
      const ext = path.extname(target).toLowerCase();
      const contentType = MIME_BY_EXT[ext];
      if (!contentType) return false;
      const isAsset = ext !== ".html";
      streamFile(req, res, target, contentType, {
        maxAgeSeconds: isAsset ? 86400 : 0,
      });
      return true;
    }
    return false;
  }

  async function handlePublic(req, res, pathname) {
    if (pathname === "/app-ads.txt") {
      await streamFile(req, res, path.join(store.publicDir, "app-ads.txt"), "text/plain; charset=utf-8");
      return;
    }
    if (
      pathname === "/privacy-policy" ||
      pathname === "/privacy-policy/" ||
      pathname === "/privacy-policy/index.html"
    ) {
      await streamFile(
        req,
        res,
        path.join(store.publicDir, "privacy-policy", "index.html"),
        "text/html; charset=utf-8",
      );
      return;
    }
    if (pathname === "/library/catalog.json") {
      let data;
      try {
        data = fs.readFileSync(store.catalogPath);
      } catch {
        sendNotFound(req, res, { closeConnection: true });
        return;
      }
      if (data.length > MAX_CATALOG_BYTES) {
        sendJson(req, res, 500, { error: "Catalog too large", code: "catalog_too_large" }, { closeConnection: true });
        return;
      }
      const etag = `"${sha256Hex(data).slice(0, 32)}"`;
      if (req.headers["if-none-match"] === etag) {
        res.writeHead(304, baseHeaders({ "Cache-Control": "no-cache", ETag: etag }, { noStore: false }));
        res.end();
        return;
      }
      sendBytes(req, res, 200, data, "application/json; charset=utf-8", {
        noStore: false,
        extraHeaders: { "Cache-Control": "no-cache", ETag: etag },
      });
      return;
    }
    if (pathname.startsWith("/library/covers/")) {
      const name = pathname.slice("/library/covers/".length);
      if (!COVER_FILE_RE.test(name)) {
        sendNotFound(req, res, { closeConnection: true });
        return;
      }
      await streamFile(req, res, path.join(store.coversDir, name), "image/png", { immutable: true });
      return;
    }
    if (pathname.startsWith("/stkpack/")) {
      const name = pathname.slice("/stkpack/".length);
      if (!PACK_FILE_RE.test(name) || !name.endsWith(".stkpack")) {
        sendNotFound(req, res, { closeConnection: true });
        return;
      }
      await streamFile(req, res, path.join(store.packsDir, name), "application/octet-stream", { immutable: true });
      return;
    }
    sendNotFound(req, res, { closeConnection: true });
  }

  async function handleUpload(req, res, url, ip) {
    const filenameRaw = url.searchParams.get("filename") || "";
    const filename = path.basename(filenameRaw.replace(/\\/g, "/"));
    const category = url.searchParams.get("category") || null;
    const replace = ["1", "true", "yes"].includes(url.searchParams.get("replace") || "0");
    const packId = url.searchParams.get("id") || null;
    if (category !== null && !CATEGORIES.includes(category)) {
      throw new LibraryError("invalid_category", "Unknown category", 400);
    }
    if (!filename || !isPackFilename(filename) || (stripPackExtension(filename) || "").trim().length === 0) {
      throw new LibraryError("invalid_pack", "Only .stkpack files are accepted", 400);
    }
    const lengthHeader = req.headers["content-length"];
    if (lengthHeader === undefined) throw new LibraryError("bad_request", "Content-Length required", 411);
    const length = Number(lengthHeader);
    if (!Number.isInteger(length) || length <= 0 || length > MAX_UPLOAD_BYTES) {
      throw new LibraryError("pack_too_large", "File is too large", 413);
    }
    const tempPath = path.join(store.tmpDir, `upload-${crypto.randomBytes(12).toString("hex")}.tmp`);
    try {
      await new Promise((resolve, reject) => {
        const out = fs.createWriteStream(tempPath);
        let received = 0;
        let done = false;
        const fail = (error) => {
          if (done) return;
          done = true;
          out.destroy();
          reject(error);
        };
        req.on("data", (chunk) => {
          received += chunk.length;
          if (received > length) {
            fail(new LibraryError("bad_request", "Incomplete upload", 400));
            return;
          }
          if (!out.write(chunk)) {
            req.pause();
            out.once("drain", () => req.resume());
          }
        });
        req.on("end", () => {
          if (done) return;
          if (received !== length) {
            fail(new LibraryError("bad_request", "Incomplete upload", 400));
            return;
          }
          out.end(() => {
            if (done) return;
            done = true;
            resolve();
          });
        });
        req.on("aborted", () => fail(new LibraryError("bad_request", "Upload aborted", 400)));
        req.on("error", () => fail(new LibraryError("bad_request", "Upload failed", 400)));
        out.on("error", () => fail(new LibraryError("server_error", "Cannot store upload", 500)));
      });
      const entry = await store.importFile(tempPath, { filename, category, replace, packId, ip });
      sendJson(req, res, 201, { pack: entry });
    } finally {
      try {
        fs.rmSync(tempPath, { force: true });
      } catch {
        // ignore cleanup failure
      }
    }
  }

  async function handleApi(req, res, url, ip) {
    const method = req.method;
    const pathname = url.pathname;

    if (method === "GET" && pathname === "/api/session") {
      const session = sessions.get(cookieValue(req, COOKIE_NAME));
      if (!session) {
        sendJson(req, res, 200, { authenticated: false });
      } else {
        sendJson(req, res, 200, { authenticated: true, csrfToken: session.csrf });
      }
      return;
    }

    if (method === "POST" && pathname === "/api/login") {
      checkOrigin(req);
      if (limiter.isBlocked(ip)) throw new LibraryError("rate_limited", "Too many attempts, try again later", 429);
      const payload = await readJsonBody(req);
      const password = payload.password;
      if (typeof password !== "string" || password.length > 512) {
        throw new LibraryError("invalid_credentials", "Invalid credentials", 401);
      }
      if (!verifyAdminPassword(password)) {
        limiter.recordFailure(ip);
        store.audit("login", "-", ip, "fail");
        throw new LibraryError("invalid_credentials", "Invalid credentials", 401);
      }
      limiter.clear(ip);
      const session = sessions.create();
      store.audit("login", "-", ip, "ok");
      let cookie = `${COOKIE_NAME}=${session.token}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${Math.floor(SESSION_TTL_MS / 1000)}`;
      if (isHttps(req)) cookie += "; Secure";
      sendJson(req, res, 200, { authenticated: true, csrfToken: session.csrf }, {
        admin: true,
        extraHeaders: { "Set-Cookie": cookie },
      });
      return;
    }

    if (method === "POST" && pathname === "/api/logout") {
      checkOrigin(req);
      const session = requireAuth(req, { csrf: true });
      sessions.revoke(session.token);
      store.audit("logout", "-", ip, "ok");
      sendJson(req, res, 200, { ok: true }, {
        admin: true,
        extraHeaders: { "Set-Cookie": `${COOKIE_NAME}=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0` },
      });
      return;
    }

    if (!pathname.startsWith("/api/packs")) throw new LibraryError("not_found", "Not found", 404);

    if (method === "GET" && pathname === "/api/packs") {
      requireAuth(req);
      const packs = store.listPacks();
      sendJson(req, res, 200, {
        packs,
        categories: [...CATEGORIES],
        totalBytes: packs.reduce((sum, pack) => sum + Number(pack.bytes || 0), 0),
      });
      return;
    }

    if (method === "POST" && pathname === "/api/packs") {
      checkOrigin(req);
      requireAuth(req, { csrf: true });
      await handleUpload(req, res, url, ip);
      return;
    }

    const prefix = "/api/packs/";
    if (pathname.startsWith(prefix)) {
      let packId;
      try {
        packId = decodeURIComponent(pathname.slice(prefix.length));
      } catch {
        throw new LibraryError("invalid_id", "Invalid pack id", 400);
      }
      if (!ID_RE.test(packId)) throw new LibraryError("invalid_id", "Invalid pack id", 400);
      if (method === "PATCH") {
        checkOrigin(req);
        requireAuth(req, { csrf: true });
        const payload = await readJsonBody(req);
        if (typeof payload.category !== "string") throw new LibraryError("invalid_category", "Category required", 400);
        const entry = await store.updateCategory(packId, payload.category, ip);
        sendJson(req, res, 200, { pack: entry });
        return;
      }
      if (method === "DELETE") {
        checkOrigin(req);
        requireAuth(req, { csrf: true });
        await store.deletePack(packId, ip);
        sendJson(req, res, 200, { ok: true });
        return;
      }
    }
    throw new LibraryError("not_found", "Not found", 404);
  }

  return async function handler(req, res) {
    const startedAt = Date.now();
    const ip = clientIp(req);
    let url;
    try {
      url = new URL(req.url || "/", "http://localhost");
    } catch {
      sendJson(req, res, 400, { error: "Bad request", code: "bad_request" }, { closeConnection: true });
      return;
    }
    const pathname = url.pathname;
    if (logRequests) {
      res.on("finish", () => {
        console.log(`${req.method} ${pathname} ${res.statusCode} ${Date.now() - startedAt}ms`);
      });
    }
    try {
      if (pathname === "/healthz") {
        sendJson(req, res, 200, { status: "ok" });
        return;
      }
      if (pathname.startsWith("/api/")) {
        await handleApi(req, res, url, ip);
        return;
      }
      if (req.method === "GET" || req.method === "HEAD") {
        if (serveStaticAdmin(req, res, pathname)) return;
        if (serveSite(req, res, pathname)) return;
        await handlePublic(req, res, pathname);
        return;
      }
      throw new LibraryError("not_found", "Not found", 404);
    } catch (error) {
      if (!(error instanceof LibraryError)) {
        console.error(error);
      }
      if (!res.headersSent) {
        sendError(req, res, error);
      } else {
        res.destroy();
      }
    }
  };
}

// ---------------------------------------------------------------------------
// Environment + CLI
// ---------------------------------------------------------------------------

function loadEnvFile(filePath) {
  if (!filePath || !fs.existsSync(filePath)) return;
  const lines = fs.readFileSync(filePath, "utf8").split(/\r?\n/);
  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line.startsWith("#")) continue;
    const eq = line.indexOf("=");
    if (eq <= 0) continue;
    const key = line.slice(0, eq).trim();
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key)) continue;
    if (Object.prototype.hasOwnProperty.call(process.env, key)) continue;
    let value = line.slice(eq + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    process.env[key] = value;
  }
}

function parseArgs(argv) {
  const options = { command: null, positional: [], replace: false };
  const rest = [...argv];
  while (rest.length) {
    const arg = rest.shift();
    if (arg === "--host") options.host = rest.shift();
    else if (arg === "--port") options.port = Number(rest.shift());
    else if (arg === "--public-dir") options.publicDir = rest.shift();
    else if (arg === "--data-dir") options.dataDir = rest.shift();
    else if (arg === "--tls-cert") options.tlsCert = rest.shift();
    else if (arg === "--tls-key") options.tlsKey = rest.shift();
    else if (arg === "--log-requests") options.logRequests = true;
    else if (arg === "--replace") options.replace = true;
    else if (!arg.startsWith("--") && options.command === null) options.command = arg;
    else if (!arg.startsWith("--")) options.positional.push(arg);
  }
  return options;
}

function resolveFromApp(value, fallback) {
  const selected = value || fallback;
  return path.isAbsolute(selected) ? selected : path.resolve(__dirname, selected);
}

function buildConfig(options) {
  const envFile = process.env.ENV_FILE
    ? path.resolve(process.cwd(), process.env.ENV_FILE)
    : path.join(__dirname, ".env");
  loadEnvFile(envFile);
  const rawPort = options.port ?? Number(process.env.PORT || 8090);
  const port = Number.isInteger(rawPort) && rawPort > 0 && rawPort < 65536 ? rawPort : 8090;
  const envLog = ["1", "true", "yes"].includes(String(process.env.LOG_REQUESTS || "").toLowerCase());
  return {
    envFile,
    publicDir: resolveFromApp(options.publicDir, process.env.PUBLIC_DIR || "public"),
    dataDir: resolveFromApp(options.dataDir, process.env.DATA_DIR || "private"),
    host: options.host || process.env.HOST || "127.0.0.1",
    port,
    tlsCert: options.tlsCert || process.env.TLS_CERT || "",
    tlsKey: options.tlsKey || process.env.TLS_KEY || "",
    logRequests: Boolean(options.logRequests) || envLog,
    adminPassword: process.env.ADMIN_PASSWORD || "",
  };
}

function requireAdminPassword(config) {
  if (!config.adminPassword) {
    throw new Error(
      `ADMIN_PASSWORD is missing. Add it to ${config.envFile} (see .env.example) or export it in the environment.`,
    );
  }
  if (config.adminPassword.length < PASSWORD_MIN) {
    throw new Error(`ADMIN_PASSWORD must be at least ${PASSWORD_MIN} characters.`);
  }
  return hashPassword(config.adminPassword);
}

function categoryForPack(name) {
  const lower = String(name || "").trim().toLowerCase();
  if (lower === "islamic") return "ISLAMIC";
  if (lower === "arabic words" || lower.startsWith("arabic words - ")) return "TEXT";
  return "FUNNY";
}

async function cmdInit(options, config) {
  requireAdminPassword(config);
  const store = new LibraryStore(config.publicDir, config.dataDir);
  console.log("Library folders are ready.");
  console.log(`Public folder (upload its contents to the website root): ${store.publicDir}`);
  console.log(`Private state folder: ${config.dataDir}`);
  console.log(`Env file: ${config.envFile}`);
}

async function cmdSeedDir(options, config) {
  const store = new LibraryStore(config.publicDir, config.dataDir);
  const sourceDir = options.positional[0];
  if (!sourceDir) throw new Error("Usage: node server.mjs seed-dir <folder> [--replace]");
  const dir = path.resolve(sourceDir);
  const files = fs.readdirSync(dir).filter((name) => name.toLowerCase().endsWith(".stkpack")).sort();
  if (!files.length) throw new Error(`No .stkpack files in ${dir}`);
  const tempDir = path.join(config.dataDir, "tmp", `seed-${crypto.randomBytes(6).toString("hex")}`);
  fs.mkdirSync(tempDir, { recursive: true });
  let imported = 0;
  try {
    for (const name of files) {
      const sourcePath = path.join(dir, name);
      let staged = sourcePath;
      const destination = path.join(store.packsDir, `${slugify(path.basename(name, ".stkpack"))}.stkpack`);
      if (path.resolve(sourcePath).toLowerCase() === path.resolve(destination).toLowerCase()) {
        staged = path.join(tempDir, name);
        fs.copyFileSync(sourcePath, staged);
      }
      try {
        const { manifest } = validateStkpack(staged);
        const entry = await store.importFile(staged, {
          filename: name,
          category: categoryForPack(manifest.name),
          replace: options.replace,
          ip: "local-seed",
        });
        console.log(`OK   ${entry.id}  v${entry.version}  [${entry.category}]  ${entry.name}`);
        imported += 1;
      } catch (error) {
        console.log(`SKIP ${name}: ${error.code || "error"} ${error.message}`);
      }
    }
  } finally {
    fs.rmSync(tempDir, { recursive: true, force: true });
  }
  console.log(`Imported ${imported}/${files.length} packs into ${store.publicDir}`);
}

function cmdServe(options, config) {
  const authRecord = requireAdminPassword(config);
  const store = new LibraryStore(config.publicDir, config.dataDir);
  const handler = createApp(store, { authRecord, logRequests: config.logRequests });
  let server;
  if (config.tlsCert && config.tlsKey) {
    const tlsOptions = {
      cert: fs.readFileSync(config.tlsCert),
      key: fs.readFileSync(config.tlsKey),
      minVersion: "TLSv1.2",
    };
    server = https.createServer(tlsOptions, handler);
  } else {
    server = http.createServer(handler);
  }
  server.requestTimeout = 5 * 60 * 1000;
  server.headersTimeout = 30 * 1000;
  server.keepAliveTimeout = 65 * 1000;
  server.on("error", (error) => {
    console.error(`Cannot start server on ${config.host}:${config.port}: ${error.message}`);
    process.exit(1);
  });
  server.listen(config.port, config.host, () => {
    const scheme = config.tlsCert && config.tlsKey ? "https" : "http";
    console.log(`Library admin: ${scheme}://${config.host}:${config.port}/admin/`);
    console.log(`Public folder: ${store.publicDir}`);
    console.log(`Private state: ${config.dataDir}`);
    console.log(`Env file: ${config.envFile}`);
  });
  const shutdown = () => {
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(0), 1000).unref();
  };
  process.on("SIGINT", shutdown);
  process.on("SIGTERM", shutdown);
}

async function main() {
  const options = parseArgs(process.argv.slice(2));
  try {
    const config = buildConfig(options);
    switch (options.command) {
      case "init":
        await cmdInit(options, config);
        break;
      case "seed-dir":
        await cmdSeedDir(options, config);
        break;
      case "serve":
        cmdServe(options, config);
        break;
      default:
        console.error(
          "Usage: node server.mjs <init|seed-dir|serve> [--host 127.0.0.1] [--port 8090] [--public-dir public] [--data-dir private]",
        );
        process.exitCode = 2;
    }
  } catch (error) {
    console.error(error.message || String(error));
    process.exitCode = 1;
  }
}

await main();
