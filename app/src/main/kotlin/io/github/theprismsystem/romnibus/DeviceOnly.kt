package io.github.theprismsystem.romnibus

/**
 * Marks Android glue that only runs on a device. Kover leaves these classes out of unit-test
 * coverage, so each one needs instrumented tests.
 */
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS)
annotation class DeviceOnly
