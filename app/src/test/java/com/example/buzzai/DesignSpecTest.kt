package com.example.buzzai

import org.junit.Assert.assertEquals
import org.junit.Test

class DesignSpecTest {
    @Test
    fun price_getsCurrencyAndThousands() {
        assertEquals("149 TL", DesignSpec.formatPrice(" 149 "))
        assertEquals("1.250 TL", DesignSpec.formatPrice("1250"))
        assertEquals("1.250.000 TL", DesignSpec.formatPrice("1250000"))
        assertEquals("249,90 TL", DesignSpec.formatPrice("249.90"))
        assertEquals("1.250 TL", DesignSpec.formatPrice("1.250"))
        assertEquals("₺149", DesignSpec.formatPrice("₺149"))
        assertEquals("", DesignSpec.formatPrice(""))
    }

    @Test
    fun discount_getsPercentSign() {
        assertEquals("%30", DesignSpec.formatDiscount("30"))
        assertEquals("1+1", DesignSpec.formatDiscount("1+1"))
        assertEquals("", DesignSpec.formatDiscount(" "))
    }

    @Test
    fun instagram_acceptsNameAndLink() {
        for (input in listOf("mavikafe", "@mavikafe", "https://www.instagram.com/mavikafe/?hl=tr")) {
            assertEquals("@mavikafe", BrandKit.handle(input))
        }
        assertEquals("", BrandKit.handle(" @ "))
        assertEquals("0555  ·  @mavikafe", BrandKit(phone = "0555", instagram = "mavikafe").contactLine)
    }
}
