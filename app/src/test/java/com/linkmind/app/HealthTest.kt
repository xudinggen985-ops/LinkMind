package com.linkmind.app
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.io.File

class HealthTest {
    @Test fun publicOnly() {
        assertTrue(allowedCheck("https://example.org/news?p=1"))
        for(url in listOf("http://example.org","https://user:pass@example.org","https://localhost/x","https://10.0.0.1/","https://example.org/reset","https://example.org/?token=abc","https://example.org/%6Cogout","https://abc.local/"))assertFalse(url,allowedCheck(url))
        for(ip in listOf("127.0.0.1","10.1.1.1","::1","169.254.169.254","192.168.1.1","100.64.0.1","fd00::1"))assertFalse(ip,publicAddress(InetAddress.getByName(ip)))
    }
    @Test fun distinctDates(){
        val a=Check().result(404,1,1).result(410,2,1).result(404,3,2)
        assertEquals(2,a.count)
        assertEquals(SiteState.RETRY,a.state)
        val gone=a.result(410,4,3)
        assertEquals(SiteState.MISSING,gone.state)
        assertEquals(gone,decodeCheck(gone.encode()))
        assertEquals(0,gone.result(200,5,4).count)
        assertEquals(1,a.result(403,4,3).result(404,5,4).count)
    }
    @Test fun notMissing(){
        for(code in listOf(0,401,403,405,429,500,503,301,200,-1)){
            var c=Check()
            repeat(4){c=c.result(code,it.toLong(),it.toLong())}
            assertNotEquals(SiteState.MISSING,c.state)
        }
    }
    @Test fun intervals(){
        val item=Check().result(200,1000,1)
        assertFalse(item.due(1000+DAY_MS*6,7))
        assertTrue(item.due(1000+DAY_MS*7,7))
        assertTrue(item.result(404,2000,2).due(2000+DAY_MS,7))
    }
    @Test fun offlineDecks(){
        val seen=mutableSetOf<String>()
        for(name in listOf("gaokao","ielts","toefl")){
            val file=listOf("src/main/assets","app/src/main/assets").map {File(it,"$name.tsv")}.first {it.exists()}
            file.forEachLine { row->
                val cells=row.split('\t')
                assertEquals(10,cells.size)
                assertTrue(cells.all {it.isNotBlank()})
                assertTrue(seen.add(cells[0].lowercase()))
            }
        }
        assertTrue(seen.size>=500)
    }
}
