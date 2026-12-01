package com.loganscott.tamrielledger

import com.loganscott.tamrielledger.data.PriceTableParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PriceTableParserTest {
    // Trimmed real excerpt of TTC's PriceTableNA.lua (Dec 2026).
    private val sample = """
        --Version = 3793
        function TamrielTradeCentrePrice:LoadPriceTableNA()
        self.PriceTable={["Data"]={[2]={[1]={[41]={[10]={[4]={["A"]=2120,["X"]=2120,["N"]=2120,["EC"]=1,["AC"]=1,},},},},},[1321]={[0]={[1]={[-1]={["A"]=18.77,["X"]=550,["N"]=4,["EC"]=3653,["AC"]=706494,["S"]=10.94,["SAC"]=345049,["SE"]=1771,["SA"]=12.62,},},},},[7]={[1]={[200]={[-1]={["A"]=216.19,["S"]=144.68,},},},},[9]={[1]={[1]={[-1]={["A"]=5.5,},},},},},["TimeStamp"]=1}
        end
    """.trimIndent()

    @Test fun prefersSaleAverage() {
        assertEquals(12.62, PriceTableParser.parse(sample, setOf(1321))[1321]!!, 0.0001)
    }

    @Test fun fallsBackToSuggestedThenListing() {
        val p = PriceTableParser.parse(sample, setOf(7, 9, 2))
        assertEquals(144.68, p[7]!!, 0.0001)
        assertEquals(5.5, p[9]!!, 0.0001)
        assertEquals(2120.0, p[2]!!, 0.0001)
    }

    @Test fun ignoresUnwantedAndMissingIds() {
        val p = PriceTableParser.parse(sample, setOf(1321, 99999))
        assertFalse(p.containsKey(2))
        assertNull(p[99999])
    }

    @Test fun parsesAmounts() {
        assertEquals(15000.0, Format.parseAmount("15k")!!, 0.0)
        assertEquals(1250.0, Format.parseAmount("1,250")!!, 0.0)
        assertEquals(1_200_000.0, Format.parseAmount("1.2m")!!, 0.0)
        assertNull(Format.parseAmount("abc"))
        assertNull(Format.parseAmount("-5"))
    }
}
