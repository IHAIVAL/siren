package io.ktor.client.engine.android

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.java.Java
import io.ktor.client.engine.java.JavaHttpConfig

/**
 * What the shared YtmItx.kt asks InnerTubeX's requests to go through: on a PC Java's own client. Ktor's engine for Android, a jar
 * of its own, was the one file missing from the user's Siren (12-23), and is not needed here.
 */
val Android: HttpClientEngineFactory<JavaHttpConfig> = Java
