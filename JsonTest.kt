package org.example.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JsonTest {

    @Test
    fun `parse primitives`() {
        assertEquals(Json.Str("hi"), Json.parse("\"hi\""))
        assertEquals(Json.Num(1.5), Json.parse("1.5"))
        assertEquals(Json.Num(-3.0), Json.parse("-3"))
        assertEquals(Json.Num(1e3), Json.parse("1e3"))
        assertEquals(Json.Bool(true), Json.parse("true"))
        assertEquals(Json.Bool(false), Json.parse("false"))
        assertEquals(Json.Null, Json.parse("null"))
    }

    @Test
    fun `parse object and array nesting`() {
        val v = Json.parse("""{"a":1,"b":[true,null,"x"],"c":{"d":"e"}}""")
        assertEquals(1, v["a"]?.asInt())
        assertEquals(true, v["b"]?.get(0)?.asBoolean())
        assertEquals(Json.Null, v["b"]?.get(1))
        assertEquals("x", v["b"]?.get(2)?.asString())
        assertEquals("e", v["c"]?.get("d")?.asString())
        assertNull(v["missing"])
    }

    @Test
    fun `parse string escapes including unicode`() {
        val v = Json.parse("\"a\\n\\t\\\"\\\\b\\u0041\"")
        assertEquals("a\n\t\"\\bA", v.asString())
    }

    @Test
    fun `empty object and array`() {
        assertEquals(Json.Obj(emptyMap()), Json.parse("{}"))
        assertEquals(Json.Arr(emptyList()), Json.parse("[]"))
    }

    @Test
    fun `stringify round trip`() {
        val original = Json.obj(
            "s" to Json.str("quote \" backslash \\ newline\n snowman ☃"),
            "n" to Json.num(42),
            "d" to Json.num(3.14),
            "b" to Json.bool(true),
            "null" to Json.Null,
            "arr" to Json.arr(listOf(Json.num(1), Json.str("x"))),
            "obj" to Json.obj("k" to Json.str("v")),
        )
        val serialized = original.stringify()
        val reparsed = Json.parse(serialized)
        assertEquals(original, reparsed)
    }

    @Test
    fun `integer-valued numbers stringify without decimal point`() {
        assertEquals("42", Json.num(42).stringify())
        assertEquals("3.14", Json.num(3.14).stringify())
    }

    @Test
    fun `escape produces valid JSON string body`() {
        val tricky = "a\"b\\c\nd\te\u0001f"
        val parsed = Json.parse("\"" + Json.escape(tricky) + "\"")
        assertEquals(tricky, parsed.asString())
    }

    @Test
    fun `malformed input throws`() {
        assertFailsWith<JsonException> { Json.parse("{") }
        assertFailsWith<JsonException> { Json.parse("[1,") }
        assertFailsWith<JsonException> { Json.parse("nul") }
        assertFailsWith<JsonException> { Json.parse("\"unterminated") }
        assertFailsWith<JsonException> { Json.parse("{} garbage") }
        assertFailsWith<JsonException> { Json.parse("") }
    }

    @Test
    fun `control characters in strings are escaped`() {
        val s = "x\u0000y"
        val out = Json.str(s).stringify()
        assertTrue(out.contains("\\u0000"), "control char should be \\u escaped, got $out")
        assertEquals(s, Json.parse(out).asString())
    }
}
