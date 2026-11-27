package com.xpulse.app.audio

import android.service.notification.NotificationListenerService

/**
 * Intentionally empty. Android only lets an app read other apps' media-session playback state
 * (play / pause / stop) if it holds notification-listener access. X-PULSE never reads, stores or
 * forwards notification content; this class overrides nothing.
 */
class XPulseListenerService : NotificationListenerService()
