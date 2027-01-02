package com.chatrg.cleanersms

data class ContactInfo(
    val name: String?,
    val photoUri: String?,
    val lookupUri: String?
)

fun ContactInfo.hasAny() = name != null || photoUri != null || lookupUri != null
