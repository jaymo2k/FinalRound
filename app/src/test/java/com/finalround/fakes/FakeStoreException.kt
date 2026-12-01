package com.finalround.fakes

/**
 * Thrown by fake repositories when `failWrites` is on. Stands in for the SQLiteException a
 * Room repository would throw; android.database classes are stubs on the plain JVM.
 */
class FakeStoreException(message: String = "Simulated store write failure") : RuntimeException(message)
