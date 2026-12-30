package io.github.muserooms.service

import android.service.notification.NotificationListenerService

/**
 * Android grants session access to enabled notification listeners. No notification callbacks are needed.
 *
 * It stays in this package: Android remembers the owner's permission by the class's full name,
 * so moving it would take the permission away with an update.
 */
class MediaAccessService : NotificationListenerService()
