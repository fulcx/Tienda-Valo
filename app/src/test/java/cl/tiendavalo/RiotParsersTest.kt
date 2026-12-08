package cl.tiendavalo

import cl.tiendavalo.data.storeDateFor
import cl.tiendavalo.riot.mergeCookies
import cl.tiendavalo.riot.parseStorefront
import cl.tiendavalo.riot.parseTokens
import cl.tiendavalo.riot.shardFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RiotParsersTest {

    @Test
    fun parseTokens_leeFragmentoDeRedireccion() {
        val url = "https://playvalorant.com/opt_in#access_token=aaa.bbb-ccc&scope=openid&iss=x" +
            "&id_token=ddd.eee_fff&token_type=Bearer&session_state=s&expires_in=3600"
        val t = parseTokens(url)!!
        assertEquals("aaa.bbb-ccc", t.accessToken)
        assertEquals("ddd.eee_fff", t.idToken)
        assertEquals(3600L, t.expiresIn)
    }

    @Test
    fun parseTokens_sinTokenDevuelveNull() {
        assertNull(parseTokens("https://playvalorant.com/opt_in"))
        assertNull(parseTokens("https://authenticate.riotgames.com/?client_id=play-valorant-web-prod"))
    }

    @Test
    fun shardFor_mapeaRegiones() {
        assertEquals("na", shardFor("latam"))
        assertEquals("na", shardFor("br"))
        assertEquals("na", shardFor("na"))
        assertEquals("eu", shardFor("eu"))
        assertEquals("ap", shardFor("ap"))
        assertEquals("kr", shardFor("kr"))
    }

    @Test
    fun parseStorefront_leeCuatroOfertas() {
        val vp = "85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741"
        fun offer(n: Int, cost: Int) = """
            {"OfferID":"offer-$n","IsDirectPurchase":true,"StartDate":"2026-12-07T00:00:00Z",
             "Cost":{"$vp":$cost},
             "Rewards":[{"ItemTypeID":"e7c63390-eda7-46e0-bb7a-a6abdacd2433","ItemID":"item-$n","Quantity":1}]}
        """
        val json = """
            {"FeaturedBundle":{},
             "SkinsPanelLayout":{
               "SingleItemOffers":["item-1","item-2","item-3","item-4"],
               "SingleItemStoreOffers":[${offer(1, 875)},${offer(2, 1275)},${offer(3, 1775)},${offer(4, 2175)}],
               "SingleItemOffersRemainingDurationInSeconds":5400},
             "UpgradeCurrencyStore":{}}
        """
        val s = parseStorefront(json)
        assertEquals(4, s.offers.size)
        assertEquals("item-2", s.offers[1].itemId)
        assertEquals("offer-2", s.offers[1].offerId)
        assertEquals(1275, s.offers[1].costVp)
        assertEquals(5400L, s.remainingSeconds)
    }

    @Test
    fun mergeCookies_reemplazaYBorra() {
        val merged = mergeCookies(
            "ssid=viejo; clid=uw1; tdid=t",
            listOf("ssid=nuevo; Path=/; Secure", "tdid=; Max-Age=0", "csid=c1; HttpOnly"),
        )
        assertEquals("ssid=nuevo; clid=uw1; csid=c1", merged)
    }

    @Test
    fun storeDateFor_usaElInicioDeLaTiendaEnUtc() {
        // A las 23:30 UTC del 7, con 1800 s restantes, la tienda es la del 7.
        val now = Instant.parse("2026-12-07T23:30:00Z")
        assertEquals(LocalDate.of(2026, 12, 7), storeDateFor(now, 1800))
        // A las 00:05 UTC del 8, con casi un día restante, la tienda es la del 8.
        val after = Instant.parse("2026-12-08T00:05:00Z")
        assertEquals(LocalDate.of(2026, 12, 8), storeDateFor(after, 86_100))
    }
}
