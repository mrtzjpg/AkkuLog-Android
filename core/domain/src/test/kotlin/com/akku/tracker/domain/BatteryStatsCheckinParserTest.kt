package com.akku.tracker.domain.parser

import com.akku.tracker.domain.model.DataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatsCheckinParserTest {

    private val parser = BatteryStatsCheckinParser()

    @Test
    fun `parses uid pwi st wl nt bt and dc lines accurately`() {
        val sampleOutput = """
            9,0,i,uid,1000,android
            9,0,i,uid,10215,com.video.player
            9,10216,i,uid,10216,com.chat.app
            9,0,l,bt,4,7200000,3600000,8000000,4000000,0,0,0,0,1800000
            9,0,l,dc,320.5,890.0,15.0,0
            9,0,l,pwi,scrn,620.0,1
            9,10215,l,pwi,uid,450.0,0
            9,10215,l,fg,3600000,5
            9,10215,l,st,3600000,0,3600000,300000,100000
            9,10215,l,wl,*walarm*,0,0,60000,4,0,0
            9,10215,l,nt,100000,50000,9000000,850000,10,5,100,80,120000
            9,10216,u,pwi,uid,95.0,0
            9,10216,u,st,180000,0,180000,1200000,0
            9,10216,u,wl,SyncWake,0,0,180000,12,0,0
            malformed,line
        """.trimIndent()

        val result = parser.parse(sampleOutput) { pkg ->
            when (pkg) {
                "com.video.player" -> "Video Player"
                "com.chat.app" -> "Chat App"
                else -> pkg
            }
        }

        assertEquals(1_800_000L, result.screenOnMs)
        assertEquals(5_400_000L, result.screenOffMs)
        assertEquals(620.0, result.screenOnMah, 0.001)
        assertEquals(1210.5, result.totalDischargedMah, 0.001)
        assertEquals(2, result.apps.size)

        val video = result.apps.first { it.packageName == "com.video.player" }
        assertEquals("Video Player", video.appLabel)
        assertEquals(DataSource.SHIZUKU, video.dataSource)
        assertEquals(450.0, video.rawFgMah + video.rawBgMah, 0.001)
        assertTrue(video.rawFgMah > video.rawBgMah)
        assertEquals(3_600_000L, video.rawFgMs)
        assertEquals(300_000L, video.rawBgMs)
        assertEquals(60_000L, video.rawWakelockMs)
        assertTrue(video.rawWifiMs > video.rawMobileMs)

        val chat = result.apps.first { it.packageName == "com.chat.app" }
        assertEquals(95.0, chat.rawFgMah + chat.rawBgMah, 0.001)
        assertTrue(chat.rawBgMah > chat.rawFgMah)
    }

    @Test
    fun `blank input returns empty result safely`() {
        val result = parser.parse("   ")
        assertTrue(result.apps.isEmpty())
        assertEquals(0L, result.screenOnMs)
    }
}
