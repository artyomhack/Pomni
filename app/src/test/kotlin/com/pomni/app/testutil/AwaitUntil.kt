package com.pomni.app.testutil

import org.junit.Assert.fail

/** Ожидание асинхронного побочного эффекта (приёмники уведомлений работают в корутине/потоке). */
fun awaitUntil(timeoutMs: Long = 5_000L, stepMs: Long = 10L, condition: () -> Boolean) {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000L
    while (System.nanoTime() < deadline) {
        if (condition()) return
        Thread.sleep(stepMs)
    }
    if (!condition()) {
        fail("Условие не выполнено за $timeoutMs мс")
    }
}
