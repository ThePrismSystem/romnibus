package io.github.theprismsystem.romnibus

/**
 * Marks Android glue that only runs on a device, a class or a whole file such as a Compose
 * component's. Kover leaves them out of unit-test coverage, so each one needs instrumented tests.
 */
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FILE)
annotation class DeviceOnly
