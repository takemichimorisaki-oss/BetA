package com.example.data.ai

import android.content.Context
import android.content.Intent
import com.example.BuildConfig
import com.example.data.util.AppDiagnosticLogger
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        AppDiagnosticLogger.info(
            TAG,
            "Firebase inicializado: projectId=${app.options.projectId}, appId=${app.options.applicationId}, package=${context.packageName}, debug=${BuildConfig.DEBUG}"
        )

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = app.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is required before installing DebugAppCheckProviderFactory.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                AppDiagnosticLogger.info(TAG, "App Check debug token inyectado desde Intent y guardado con commit().")
            } else {
                AppDiagnosticLogger.warn(
                    TAG,
                    "APK Debug sin extra FIREBASE_APPCHECK_DEBUG_TOKEN (normal al abrir directo en celular; requiere token de depuración registrado en Firebase Console o APK Release con reCAPTCHA)."
                )
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppDiagnosticLogger.info(TAG, "DebugAppCheckProviderFactory instalado.")

            // Non-blocking diagnostic check to surface real App Check errors in logs
            FirebaseAppCheck.getInstance().getAppCheckToken(false)
                .addOnSuccessListener { result ->
                    val tokenPreview = result.token.take(12)
                    AppDiagnosticLogger.info(TAG, "App Check token obtenido correctamente (prefijo=$tokenPreview...).")
                }
                .addOnFailureListener { err ->
                    val storedSecret = context.getSharedPreferences(
                        "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                        Context.MODE_PRIVATE
                    ).getString(DEBUG_SECRET_KEY, null)
                    val secretHint = if (!storedSecret.isNullOrBlank()) {
                        " DebugSecret local del dispositivo: $storedSecret"
                    } else ""
                    AppDiagnosticLogger.error(
                        TAG,
                        "Fallo al obtener token de App Check en modo Debug.$secretHint",
                        err
                    )
                }
        } else {
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    AppDiagnosticLogger.info(TAG, "RecaptchaAppCheckProviderFactory instalado.")
                } else {
                    AppDiagnosticLogger.error(TAG, "El recurso recaptcha_site_key está vacío.")
                }
            } else {
                AppDiagnosticLogger.error(TAG, "No se encontró el recurso recaptcha_site_key en el paquete.")
            }
        }
    } catch (e: Exception) {
        AppDiagnosticLogger.error(TAG, "Error crítico inicializando Firebase App Check", e)
    }
}
