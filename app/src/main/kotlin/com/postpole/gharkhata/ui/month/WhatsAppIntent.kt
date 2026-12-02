package com.postpole.gharkhata.ui.month

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.postpole.gharkhata.R

/**
 * Opens a plain WhatsApp chat (`https://wa.me/<digits>`, no text) with ACTION_VIEW. No package is forced and
 * nothing is resolved first, so no `<queries>` entry is needed; a browser may handle it when WhatsApp is absent.
 * A missing handler is an expected device limitation: Toast only. Anything else is also reported to [onError].
 */
internal fun launchWhatsAppChat(context: Context, url: String, onError: (Exception) -> Unit) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.month_whatsapp_no_app, Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, R.string.month_whatsapp_no_app, Toast.LENGTH_SHORT).show()
        onError(e)
    }
}
