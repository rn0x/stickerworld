"use strict";

// Links shown on the landing page. Update them if your repository or contact details change.
const CONFIG = {
  playUrl: "https://play.google.com/store/apps/details?id=com.rn0x.stickerworld",
  githubUrl: "https://github.com/rn0x/stickerworld",
  githubLabel: "github.com/rn0x/stickerworld",
  emailUrl: "mailto:rn0x.me@gmail.com",
  whatsappUrl: "https://wa.me/966553556010",
  whatsappLabel: "+966 55 355 6010",
};

const SCREENS = [
  "01-home",
  "02-addstickers",
  "03-sound",
  "06-newpack",
  "04-pack-reactions",
  "05-pack-hearts",
  "07-settings",
  "08-about",
];

const I18N = {
  ar: {
    title: "Sticker World — عالم الملصقات",
    metaDesc: "تطبيق أندرويد لصناعة ملصقات واتساب الثابتة والمتحركة والملصقات الصوتية.",
    brandTag: "عالم الملصقات",
    navFeatures: "المميزات",
    navGallery: "الشاشات",
    navDownload: "التحميل",
    navContact: "التواصل",
    heroBadge: "تطبيق أندرويد لصناعة ملصقات واتساب",
    heroTitle: "اصنع ملصقات واتساب بصوتك ولمستك",
    heroSub:
      "حوّل صورك ومقاطعك وتسجيلاتك الصوتية إلى ملصقات ثابتة ومتحركة بصوت، ونظّمها في حزم جاهزة لواتساب.",
    btnPlay: "احصل عليه من Google Play",
    btnGithub: "GitHub",
    metaAndroid: "Android 8.0+",
    metaLang: "عربي / English",
    metaVersion: "الإصدار 1.0.0",
    featuresEyebrow: "المميزات",
    featuresTitle: "كل ما تحتاجه لصناعة ملصقات احترافية",
    featuresSub: "أدوات بسيطة وقوية لتحويل أي لحظة إلى ملصق جاهز لواتساب.",
    f1Title: "ملصقات ثابتة ومتحركة",
    f1Text: "حوّل الصور ومقاطع الفيديو وملفات GIF إلى ملصقات مقاس 512×512 بجودة عالية.",
    f2Title: "ملصقات بصوت",
    f2Text: "سجّل صوتك أو أضف مقطعًا صوتيًا لأي ملصق متحرك بصيغة Opus.",
    f3Title: "مكتبة حزم عامة",
    f3Text: "تصفّح مكتبة الحزم المنشورة ونزّل ما يعجبك بضغطة زر.",
    f4Title: "محرر متكامل",
    f4Text: "قصّ، أضف نصوصًا وإيموجي، ورتّب الملصقات داخل الحزمة بسهولة.",
    f5Title: "دعم كامل للعربية",
    f5Text: "واجهة عربية RTL مع أوضاع المظهر الداكن والفاتح.",
    f6Title: "جاهز لواتساب",
    f6Text: "أضف أي حزمة إلى واتساب أو واتساب بزنس مباشرة.",
    galleryEyebrow: "المعرض",
    galleryTitle: "شاشات التطبيق",
    gallerySub: "لقطات حقيقية من التطبيق — بدّل اللغة لمشاهدة الواجهتين.",
    stepsEyebrow: "ثلاث خطوات",
    stepsTitle: "كيف تصنع ملصقك؟",
    s1Title: "اختر نوع الحزمة",
    s1Text: "ثابتة أو متحركة، وسمّها كما تحب.",
    s2Title: "أضف المحتوى",
    s2Text: "صور وفيديو وGIF، أو صوت عبر الميكروفون.",
    s3Title: "أضف إلى واتساب",
    s3Text: "راجع ملصقاتك ثم أضف الحزمة بضغطة واحدة.",
    downloadEyebrow: "التحميل",
    downloadTitle: "حمّل Sticker World الآن",
    downloadSub: "متاح على Google Play، وتجد الإصدارات والمستودع على GitHub.",
    downloadNote: "Android 8.0 أو أحدث • الإصدار 1.0.0",
    contactEyebrow: "التواصل",
    contactTitle: "تواصل معنا",
    contactSub: "اقتراح، مشكلة، أو فكرة؟ نحب نسمع منك.",
    contactEmail: "البريد الإلكتروني",
    contactWhatsApp: "واتساب",
    footerNote: "Sticker World تطبيق مستقل، وغير تابع لشركة WhatsApp LLC أو Meta Platforms, Inc.",
    footerPrivacy: "سياسة الخصوصية",
    footerContact: "التواصل",
  },
  en: {
    title: "Sticker World — Voice & Animated Sticker Maker",
    metaDesc: "Android app for creating static, animated and sound WhatsApp sticker packs.",
    brandTag: "Sticker maker",
    navFeatures: "Features",
    navGallery: "Screenshots",
    navDownload: "Download",
    navContact: "Contact",
    heroBadge: "Android app for WhatsApp stickers",
    heroTitle: "Create WhatsApp stickers with your voice and style",
    heroSub:
      "Turn your photos, videos and voice recordings into static and animated stickers with sound, organized into ready-to-share WhatsApp packs.",
    btnPlay: "Get it on Google Play",
    btnGithub: "GitHub",
    metaAndroid: "Android 8.0+",
    metaLang: "English / العربية",
    metaVersion: "Version 1.0.0",
    featuresEyebrow: "Features",
    featuresTitle: "Everything you need for polished stickers",
    featuresSub: "Simple, powerful tools that turn any moment into a ready WhatsApp sticker.",
    f1Title: "Static & animated stickers",
    f1Text: "Turn photos, videos and GIFs into crisp 512×512 stickers.",
    f2Title: "Stickers with sound",
    f2Text: "Record your voice or attach an Opus audio clip to any animated sticker.",
    f3Title: "Public pack library",
    f3Text: "Browse published packs and download the ones you like in one tap.",
    f4Title: "Complete editor",
    f4Text: "Crop, add text and emoji, and arrange stickers inside a pack with ease.",
    f5Title: "Full Arabic support",
    f5Text: "RTL Arabic interface with dark and light themes.",
    f6Title: "WhatsApp ready",
    f6Text: "Add any pack directly to WhatsApp or WhatsApp Business.",
    galleryEyebrow: "Gallery",
    galleryTitle: "App screenshots",
    gallerySub: "Real screenshots from the app — switch language to see both interfaces.",
    stepsEyebrow: "Three steps",
    stepsTitle: "How to make your sticker",
    s1Title: "Choose a pack type",
    s1Text: "Static or animated, and give it a name you like.",
    s2Title: "Add your content",
    s2Text: "Photos, video and GIFs, or record sound with the microphone.",
    s3Title: "Add to WhatsApp",
    s3Text: "Review your stickers and add the pack in one tap.",
    downloadEyebrow: "Download",
    downloadTitle: "Download Sticker World",
    downloadSub: "Available on Google Play, with releases and source on GitHub.",
    downloadNote: "Android 8.0 or newer • Version 1.0.0",
    contactEyebrow: "Contact",
    contactTitle: "Get in touch",
    contactSub: "A suggestion, a bug, or an idea? We would love to hear from you.",
    contactEmail: "Email",
    contactWhatsApp: "WhatsApp",
    footerNote: "Sticker World is an independent app, not affiliated with WhatsApp LLC or Meta Platforms, Inc.",
    footerPrivacy: "Privacy policy",
    footerContact: "Contact",
  },
};

function applyConfig() {
  document.querySelectorAll("[data-config]").forEach((el) => {
    const value = CONFIG[el.getAttribute("data-config")];
    if (value) el.setAttribute("href", value);
  });
  document.querySelectorAll("[data-config-text]").forEach((el) => {
    const value = CONFIG[el.getAttribute("data-config-text")];
    if (value) el.textContent = value;
  });
}

function buildGallery(lang) {
  const track = document.getElementById("gallery-track");
  if (!track) return;
  track.replaceChildren();
  for (const name of SCREENS) {
    const card = document.createElement("a");
    card.className = "shot-card";
    card.href = "#download";
    const img = document.createElement("img");
    img.loading = "lazy";
    img.width = 540;
    img.height = 960;
    img.alt = "Sticker World screenshot " + name;
    img.src = `/site/assets/screens/${lang}-${name}.webp`;
    card.appendChild(img);
    track.appendChild(card);
  }
}

function applyLanguage(lang) {
  const normalized = lang === "en" ? "en" : "ar";
  const dictionary = I18N[normalized];
  document.documentElement.lang = normalized;
  document.documentElement.dir = normalized === "ar" ? "rtl" : "ltr";
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.getAttribute("data-i18n");
    if (key && dictionary[key]) {
      if (el.tagName === "TITLE" || el.tagName === "META") {
        el.setAttribute("content", dictionary[key]);
        if (el.tagName === "TITLE") el.textContent = dictionary[key];
      } else {
        el.textContent = dictionary[key];
      }
    }
  });
  const hero = document.getElementById("hero-shot");
  if (hero) {
    hero.src = `/site/assets/screens/${normalized}-01-home.webp`;
    hero.alt = dictionary.heroTitle;
  }
  const feature = document.getElementById("feature-shot");
  if (feature) {
    feature.src = `/site/assets/feature-${normalized}.webp`;
  }
  const toggle = document.getElementById("lang-toggle");
  if (toggle) toggle.textContent = normalized === "ar" ? "English" : "العربية";
  buildGallery(normalized);
  try {
    localStorage.setItem("sw-lang", normalized);
  } catch {
    // ignore storage failures
  }
}

function initReveal() {
  const items = document.querySelectorAll(".reveal");
  if (!("IntersectionObserver" in window)) {
    items.forEach((item) => item.classList.add("visible"));
    return;
  }
  const observer = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add("visible");
          observer.unobserve(entry.target);
        }
      });
    },
    { threshold: 0.12 },
  );
  items.forEach((item) => observer.observe(item));
}

document.addEventListener("DOMContentLoaded", () => {
  applyConfig();
  let stored = null;
  try {
    stored = localStorage.getItem("sw-lang");
  } catch {
    stored = null;
  }
  applyLanguage(stored || "ar");
  const toggle = document.getElementById("lang-toggle");
  if (toggle) {
    toggle.addEventListener("click", () => {
      applyLanguage(document.documentElement.lang === "ar" ? "en" : "ar");
    });
  }
  initReveal();
});
