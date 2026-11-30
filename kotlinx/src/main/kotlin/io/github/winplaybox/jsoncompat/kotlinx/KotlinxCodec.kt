package io.github.winplaybox.jsoncompat.kotlinx

import io.github.winplaybox.jsoncompat.Codec
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/**
 * [Codec] backed by the application's own [Json] instance, so checks exercise the real configuration
 * (`ignoreUnknownKeys`, `explicitNulls`, `encodeDefaults`, class discriminator, serializers module).
 */
public class KotlinxCodec<T>(private val json: Json, private val serializer: KSerializer<T>) : Codec<T> {
    override fun decode(json: String): T = this.json.decodeFromString(serializer, json)

    override fun encode(value: T): String = json.encodeToString(serializer, value)
}

/** Creates a [KotlinxCodec] for the reified type `T`. */
public inline fun <reified T> kotlinxCodec(json: Json = Json): KotlinxCodec<T> = KotlinxCodec(json, json.serializersModule.serializer())
