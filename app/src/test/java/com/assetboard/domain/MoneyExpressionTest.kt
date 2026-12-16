package com.assetboard.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyExpressionTest {
    @Test fun intermediateDivisionsAreRoundedOnlyAtTheFinalCent() {
        assertEquals(34L, Money.parse("1/3*1.005"))
        assertEquals(-34L, Money.parse("-(1/3)*1.005"))
        assertEquals(33_333_333_333L, Money.parse("1/3*1000000000"))
    }

    @Test fun plainAmountsReadAsBefore() {
        assertEquals(166_024L, Money.parse("1,660.24"))
        assertEquals(-35_000L, Money.parse("-350"))
        assertNull(Money.parse("1.234"))
        assertNull(Money.parse(""))
    }

    @Test fun sumsAreWorkedOut() {
        assertEquals(1_235_000L, Money.parse("12000+350"))
        assertEquals(1_165_000L, Money.parse("12000 − 350"))
        assertEquals(599_850L, Money.parse("3×1999.5"))
        assertEquals(34_000L, Money.parse("(800-120)/2"))
        // × and ÷ before + and −.
        assertEquals(700L, Money.parse("1+2*3"))
        assertEquals(-5_000L, Money.parse("-100+50"))
        // Division rounds to the cent.
        assertEquals(3_333L, Money.parse("100/3"))
        assertEquals(1_000_00L, Money.parse("¥500+¥500"))
    }

    @Test fun brokenSumsAreNothing() {
        assertNull(Money.parse("12000+"))
        assertNull(Money.parse("1/0"))
        assertNull(Money.parse("(1+2"))
        assertNull(Money.parse("1++"))
        assertNull(Money.parse("abc"))
    }

    @Test fun whatCountsAsASum() {
        assertTrue(Money.isExpression("1+2"))
        assertTrue(Money.isExpression("3×4"))
        assertFalse(Money.isExpression("-350"))
        assertFalse(Money.isExpression("1,660.24"))
    }

    @Test fun currencyUnitsAndSymbolsParseCleanly() {
        assertEquals(CurrencyUnit.CNY, CurrencyUnit.fromCode(null))
        assertEquals(CurrencyUnit.USD, CurrencyUnit.fromCode("USD"))
        assertEquals(CurrencyUnit.JPY, CurrencyUnit.fromCode("JPY"))
        assertEquals(CurrencyUnit.CNY, CurrencyUnit.fromCode("UNKNOWN"))
        assertEquals(123_45L, Money.parse("$123.45"))
        assertEquals(50_000_00L, Money.parse("JP¥50,000"))
        assertEquals(88_00L, Money.parse("HK$88"))
        assertEquals(99_99L, Money.parse("€99.99"))
        assertEquals(42_50L, Money.parse("£42.50"))
    }
}
