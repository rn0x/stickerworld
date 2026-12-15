package com.stickerworld.core.ads

import android.app.Activity
import android.content.Context
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class UmpConsent
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : AdsConsent {
        private val information = UserMessagingPlatform.getConsentInformation(context)
        private val formRequested = AtomicBoolean(false)

        override fun canRequestAds(): Boolean = runCatching { information.canRequestAds() }.getOrDefault(false)

        override fun privacyOptionsRequired(): Boolean =
            runCatching {
                information.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            }.getOrDefault(false)

        override suspend fun refresh(activity: Activity): Boolean {
            // The form is a once-per-process prompt; later launches reuse the answer.
            if (!formRequested.compareAndSet(false, true)) return canRequestAds()
            return suspendCancellableCoroutine { continuation ->
                val params =
                    ConsentRequestParameters
                        .Builder()
                        .setTagForUnderAgeOfConsent(false)
                        .build()
                information.requestConsentInfoUpdate(
                    activity,
                    params,
                    {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                            if (continuation.isActive) {
                                continuation.resume(error == null && canRequestAds())
                            }
                        }
                    },
                    {
                        // A failed update must not block the app; ads stay off.
                        if (continuation.isActive) continuation.resume(false)
                    },
                )
            }
        }

        override fun showPrivacyOptions(
            activity: Activity,
            onFinished: (Boolean) -> Unit,
        ) {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
                onFinished(error == null)
            }
        }
    }
