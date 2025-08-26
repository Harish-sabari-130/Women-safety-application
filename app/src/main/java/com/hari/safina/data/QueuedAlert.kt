package com.hari.safina.data

// Simple class to hold the details of an unsent alert
data class QueuedAlert(val phoneNumber: String, val message: String, val timestamp: Long)