package id.moto.link.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class MessagesTest
{
  @Test
  public void helloRoundTrip() throws ProtocolException
  {
    Message m = Messages.hello("1.0.0", "Pixel \"8\" ✓");
    assertEquals(Protocol.HELLO, m.type);
    assertEquals("{\"v\":1,\"app\":\"1.0.0\",\"name\":\"Pixel \\\"8\\\" ✓\"}", m.text());
    Messages.Hello h = Messages.parseHello(m);
    assertEquals(Protocol.VERSION, h.version);
    assertEquals("1.0.0", h.app);
    assertEquals("Pixel \"8\" ✓", h.name);
    assertTrue(Protocol.isCompatible(h.version));
  }

  @Test
  public void helloFromNewerPeerParses() throws ProtocolException
  {
    Messages.Hello h = Messages.parseHello(Message.json(Protocol.HELLO, "{\"v\":2,\"app\":\"2.0\",\"x\":[1,{}]}"));
    assertEquals(2, h.version);
    assertEquals("", h.name);
    assertFalse(Protocol.isCompatible(h.version));
  }

  @Test
  public void helloNeedsVersion()
  {
    assertThrows(ProtocolException.class, () -> Messages.parseHello(Message.json(Protocol.HELLO, "{\"app\":\"1\"}")));
    assertThrows(ProtocolException.class, () -> Messages.parseHello(Message.json(Protocol.HELLO, "[1]")));
    assertThrows(ProtocolException.class, () -> Messages.parseHello(Messages.battery(5, false)));
  }

  @Test
  public void batteryRoundTrip() throws ProtocolException
  {
    Message m = Messages.battery(77, true);
    assertEquals("{\"level\":77,\"charging\":true}", m.text());
    Messages.Battery b = Messages.parseBattery(m);
    assertEquals(77, b.level);
    assertTrue(b.charging);
    assertThrows(ProtocolException.class,
                 () -> Messages.parseBattery(Message.json(Protocol.BATTERY, "{\"level\":101}")));
  }

  @Test
  public void pingPong() throws ProtocolException
  {
    assertEquals(1764483120123L, Messages.parseTime(Messages.ping(1764483120123L)));
    assertEquals(42L, Messages.parseTime(Messages.pong(42L)));
    assertThrows(ProtocolException.class, () -> Messages.parseTime(Messages.battery(1, false)));
  }

  @Test
  public void jsonValues() throws ProtocolException
  {
    Map<String, Object> o = Json.parseObject(
        " { \"a\" : -12 , \"b\":1.5e2,\"c\":\"x\\n\\u00e9\\/\",\"d\":[true,false,null],\"e\":{},\"f\":[] } ");
    assertEquals(-12L, o.get("a"));
    assertEquals(150.0, o.get("b"));
    assertEquals("x\né/", o.get("c"));
    assertEquals(Arrays.asList(true, false, null), o.get("d"));
    assertTrue(((Map<?, ?>) o.get("e")).isEmpty());
    assertTrue(((List<?>) o.get("f")).isEmpty());
    assertEquals(150, Json.getInt(o, "b", 0));
    assertEquals(7, Json.getInt(o, "missing", 7));
    assertEquals("fallback", Json.getString(o, "a", "fallback"));
  }

  @Test
  public void jsonWriteRoundTrip() throws ProtocolException
  {
    Map<String, Object> o = new LinkedHashMap<>();
    o.put("s", "tab\tquote\"slash\\ctrl\u0001");
    o.put("n", 3);
    o.put("d", -6.91766);
    o.put("nan", Double.NaN);
    o.put("list", Arrays.asList(1, "two", null));
    String text = Json.write(o);
    Map<String, Object> back = Json.parseObject(text);
    assertEquals(o.get("s"), back.get("s"));
    assertEquals(3L, back.get("n"));
    assertEquals(-6.91766, back.get("d"));
    assertNull(back.get("nan"));
    assertEquals(Arrays.asList(1L, "two", null), back.get("list"));
  }

  @Test
  public void jsonRejectsMalformed()
  {
    for (String bad : new String[] {"", "{", "{\"a\"}", "{\"a\":}", "[1,]", "{\"a\":1}x", "\"\\q\"", "tru", "-", "{a:1}",
                                    "\"\\u12\""})
      assertThrows(bad, ProtocolException.class, () -> Json.parse(bad));
    StringBuilder deep = new StringBuilder();
    for (int i = 0; i < 100; ++i)
      deep.append('[');
    assertThrows(ProtocolException.class, () -> Json.parse(deep.toString()));
  }

  @Test
  public void bigIntegerFallsBackToDouble() throws ProtocolException
  {
    assertEquals(1e20, Json.parse("100000000000000000000"));
  }
}
