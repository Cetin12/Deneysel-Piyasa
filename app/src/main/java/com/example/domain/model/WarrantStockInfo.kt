package com.example.domain.model

enum class StockSector(val label: String) {
    ALL("Tümü"),
    BANKING("Bankacılık"),
    AVIATION("Havacılık"),
    INDUSTRY_ENERGY("Sanayi & Enerji"),
    HOLDING("Holding & GYO"),
    TECH_DEFENSE("Teknoloji & İletişim"),
    RETAIL("Perakende & Gıda")
}

data class WarrantStockInfo(
    val symbol: String,
    val companyName: String,
    val sector: StockSector,
    val indexMembership: String,
    val warrantIssuers: List<String>,
    val activeWarrantCount: Int,
    val callCount: Int,
    val putCount: Int,
    val liquidityTier: String,
    val hasWarrant: Boolean = true,
    val hasViopFutures: Boolean = true,
    val viopContractCode: String = "F_$symbol"
) {
    val yahooTicker: String get() = "$symbol.IS"
}

object BistWarrantUniverse {
    val stocks: List<WarrantStockInfo> = listOf(
        // Havacılık
        WarrantStockInfo(
            symbol = "THYAO",
            companyName = "Türk Hava Yolları",
            sector = StockSector.AVIATION,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 26,
            callCount = 16,
            putCount = 10,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "PGSUS",
            companyName = "Pegasus Hava Taşımacılığı",
            sector = StockSector.AVIATION,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 16,
            callCount = 10,
            putCount = 6,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "TAVHL",
            companyName = "TAV Havalimanları",
            sector = StockSector.AVIATION,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 12,
            callCount = 8,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),

        // Bankacılık
        WarrantStockInfo(
            symbol = "GARAN",
            companyName = "Garanti BBVA",
            sector = StockSector.BANKING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 24,
            callCount = 15,
            putCount = 9,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "AKBNK",
            companyName = "Akbank",
            sector = StockSector.BANKING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 22,
            callCount = 14,
            putCount = 8,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "YKBNK",
            companyName = "Yapı ve Kredi Bankası",
            sector = StockSector.BANKING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 20,
            callCount = 12,
            putCount = 8,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "ISCTR",
            companyName = "İş Bankası (C)",
            sector = StockSector.BANKING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 18,
            callCount = 11,
            putCount = 7,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "VAKBN",
            companyName = "VakıfBank",
            sector = StockSector.BANKING,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "HALKB",
            companyName = "Halkbank",
            sector = StockSector.BANKING,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "TSKB",
            companyName = "TSKB",
            sector = StockSector.BANKING,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 6,
            callCount = 4,
            putCount = 2,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "SKBNK",
            companyName = "Şekerbank",
            sector = StockSector.BANKING,
            indexMembership = "BIST 100",
            warrantIssuers = emptyList(),
            activeWarrantCount = 0,
            callCount = 0,
            putCount = 0,
            liquidityTier = "VİOP Pay Vadeli",
            hasWarrant = false,
            hasViopFutures = true
        ),

        // Holding & GYO
        WarrantStockInfo(
            symbol = "KCHOL",
            companyName = "Koç Holding",
            sector = StockSector.HOLDING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant"),
            activeWarrantCount = 18,
            callCount = 11,
            putCount = 7,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "SAHOL",
            companyName = "Sabancı Holding",
            sector = StockSector.HOLDING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 16,
            callCount = 10,
            putCount = 6,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "EKGYO",
            companyName = "Emlak Konut GYO",
            sector = StockSector.HOLDING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant"),
            activeWarrantCount = 14,
            callCount = 9,
            putCount = 5,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "ALARK",
            companyName = "Alarko Holding",
            sector = StockSector.HOLDING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "DOHOL",
            companyName = "Doğan Holding",
            sector = StockSector.HOLDING,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "ENKAI",
            companyName = "Enka İnşaat",
            sector = StockSector.HOLDING,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta-Yüksek Likidite"
        ),

        // Sanayi & Enerji
        WarrantStockInfo(
            symbol = "TUPRS",
            companyName = "Tüpraş",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 22,
            callCount = 14,
            putCount = 8,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "EREGL",
            companyName = "Ereğli Demir Çelik",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 20,
            callCount = 12,
            putCount = 8,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "SISE",
            companyName = "Şişecam",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 16,
            callCount = 10,
            putCount = 6,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "PETKM",
            companyName = "Petkim",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 16,
            callCount = 10,
            putCount = 6,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "KRDMD",
            companyName = "Kardemir (D)",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 14,
            callCount = 9,
            putCount = 5,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "FROTO",
            companyName = "Ford Otosan",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 12,
            callCount = 8,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "TOASO",
            companyName = "Tofaş Oto Fabrika",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 12,
            callCount = 8,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "DOAS",
            companyName = "Doğuş Otomotiv",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "ARCLK",
            companyName = "Arçelik",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "VESTL",
            companyName = "Vestel Elektronik",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "SASA",
            companyName = "SASA Polyester",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 14,
            callCount = 9,
            putCount = 5,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "HEKTS",
            companyName = "Hektaş",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "GUBRF",
            companyName = "Gübre Fabrikaları",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "ASTOR",
            companyName = "Astor Enerji",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 12,
            callCount = 8,
            putCount = 4,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "KONTR",
            companyName = "Kontrolmatik Teknoloji",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "AKSEN",
            companyName = "Aksa Enerji",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 50",
            warrantIssuers = emptyList(),
            activeWarrantCount = 0,
            callCount = 0,
            putCount = 0,
            liquidityTier = "VİOP Pay Vadeli",
            hasWarrant = false,
            hasViopFutures = true
        ),
        WarrantStockInfo(
            symbol = "ODAS",
            companyName = "Odaş Elektrik",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 50",
            warrantIssuers = emptyList(),
            activeWarrantCount = 0,
            callCount = 0,
            putCount = 0,
            liquidityTier = "VİOP Pay Vadeli",
            hasWarrant = false,
            hasViopFutures = true
        ),
        WarrantStockInfo(
            symbol = "OYAKC",
            companyName = "Oyak Çimento",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "BRSAN",
            companyName = "Borusan Boru Sanayi",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta Likidite"
        ),
        WarrantStockInfo(
            symbol = "KOZAL",
            companyName = "Koza Altın",
            sector = StockSector.INDUSTRY_ENERGY,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 12,
            callCount = 8,
            putCount = 4,
            liquidityTier = "Yüksek Likidite"
        ),

        // Teknoloji & İletişim
        WarrantStockInfo(
            symbol = "ASELS",
            companyName = "Aselsan",
            sector = StockSector.TECH_DEFENSE,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant", "İnfo Varant"),
            activeWarrantCount = 20,
            callCount = 13,
            putCount = 7,
            liquidityTier = "Çok Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "TCELL",
            companyName = "Turkcell",
            sector = StockSector.TECH_DEFENSE,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant"),
            activeWarrantCount = 16,
            callCount = 10,
            putCount = 6,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "TTKOM",
            companyName = "Türk Telekom",
            sector = StockSector.TECH_DEFENSE,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 12,
            callCount = 8,
            putCount = 4,
            liquidityTier = "Yüksek Likidite"
        ),

        // Perakende & Gıda
        WarrantStockInfo(
            symbol = "BIMAS",
            companyName = "BİM Birleşik Mağazalar",
            sector = StockSector.RETAIL,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "Yapı Kredi Varant"),
            activeWarrantCount = 14,
            callCount = 9,
            putCount = 5,
            liquidityTier = "Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "MGROS",
            companyName = "Migros Ticaret",
            sector = StockSector.RETAIL,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant", "İnfo Varant"),
            activeWarrantCount = 10,
            callCount = 6,
            putCount = 4,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "SOKM",
            companyName = "Şok Marketler",
            sector = StockSector.RETAIL,
            indexMembership = "BIST 50",
            warrantIssuers = emptyList(),
            activeWarrantCount = 0,
            callCount = 0,
            putCount = 0,
            liquidityTier = "VİOP Pay Vadeli",
            hasWarrant = false,
            hasViopFutures = true
        ),
        WarrantStockInfo(
            symbol = "ULKER",
            companyName = "Ülker Bisküvi",
            sector = StockSector.RETAIL,
            indexMembership = "BIST 50",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta-Yüksek Likidite"
        ),
        WarrantStockInfo(
            symbol = "AEFES",
            companyName = "Anadolu Efes",
            sector = StockSector.RETAIL,
            indexMembership = "BIST 30",
            warrantIssuers = listOf("İş Varant"),
            activeWarrantCount = 8,
            callCount = 5,
            putCount = 3,
            liquidityTier = "Orta-Yüksek Likidite"
        )
    )

    fun findBySymbol(symbol: String): WarrantStockInfo? =
        stocks.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
}
