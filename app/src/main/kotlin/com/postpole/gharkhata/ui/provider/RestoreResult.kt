package com.postpole.gharkhata.ui.provider

/** Outcome of restoring an archived provider. */
enum class RestoreResult {
    RESTORED,

    /** Free user already has [FREE_ACTIVE_PROVIDER_LIMIT] active providers; show the Pro sheet. */
    LIMIT_REACHED,

    /** The provider is missing or already active. Nothing was done or logged (makes a double tap safe). */
    NOT_ARCHIVED,
}
