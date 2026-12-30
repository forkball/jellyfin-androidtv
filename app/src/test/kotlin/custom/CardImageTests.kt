package org.jellyfin.androidtv.custom

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class CardImageTests : FunSpec({
	test("getCardImageSize() rounds up to a shared width") {
		getCardImageSize(200, 2f / 3f) shouldBe CardImageSize(240, 360)
		getCardImageSize(240, 2f / 3f) shouldBe CardImageSize(240, 360)
		getCardImageSize(241, 2f / 3f) shouldBe CardImageSize(320, 480)
		getCardImageSize(533, 16f / 9f) shouldBe CardImageSize(640, 360)
	}

	test("getCardImageSize() keeps widths above the largest shared one") {
		getCardImageSize(1200, 16f / 9f) shouldBe CardImageSize(1200, 675)
	}

	test("getCardImageSize() never returns an empty size") {
		getCardImageSize(100, 1000f) shouldBe CardImageSize(160, 1)
	}
})
