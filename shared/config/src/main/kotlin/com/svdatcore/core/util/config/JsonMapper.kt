package com.svdatcore.core.util.config

import kotlinx.serialization.json.*


class JsonObjectToMap {
    private fun transform(jsonElement: JsonElement): Any? {
        return when (jsonElement) {
            is JsonArray -> transformJsonArray(jsonElement)
            is JsonObject -> transformJsonObject(jsonElement)
            is JsonPrimitive -> transformJsonPrimitive(jsonElement)
        }
    }

    fun transformJsonObject(jsonObject: JsonObject): Map<String, Any?> {
        return jsonObject.mapValues {
            transform(it.value)
        }
    }

    fun transformJsonArray(jsonArray: JsonArray): List<Any?> {
        return jsonArray.map {
            transform(it)
        }
    }

    private fun transformJsonPrimitive(primitive: JsonPrimitive): Any? {
        if (primitive.isString) {
            return primitive.content
        }
        if (primitive == JsonNull) return null
        //bool or number
        primitive.booleanOrNull?.let {
            return it
        }
        if (primitive.content.contains(".")) {
            return primitive.double
        }
        return primitive.long
    }
}
