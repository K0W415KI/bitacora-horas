package bitacora.nucleo

import org.json.JSONException
import org.json.JSONObject

/**
 * Lo que un teléfono le pasa al otro en cada encuentro. Son datos inventados: número de jornada,
 * hora y si la jornada sigue. El acuse usa el mismo formato, con jornada 0.
 */
data class Paquete(val jornada: Int, val t: Long, val trabajando: Boolean, val red: String = "") {
    /** Cerrado tiene que entrar en un valor de Bluetooth (512 bytes): por eso lleva solo esto. */
    fun bytes(): ByteArray = JSONObject().put("j", jornada).put("t", t).put("e", trabajando)
        .put("red", red.take(12)).toString().toByteArray()

    companion object {
        fun de(b: ByteArray): Paquete? = try {
            JSONObject(String(b)).run { Paquete(getInt("j"), getLong("t"), optBoolean("e"), optString("red")) }
        } catch (e: JSONException) { null }
    }
}
