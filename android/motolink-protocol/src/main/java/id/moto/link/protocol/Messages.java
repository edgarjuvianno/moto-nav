package id.moto.link.protocol;

import java.util.LinkedHashMap;
import java.util.Map;

/// Typed builders and parsers for the M1 messages.
public final class Messages
{
  private Messages() {}

  /// Sent by both sides right after the link is up. A different {@link #version} means one app needs an update.
  public static final class Hello
  {
    public final int version;
    public final String app;
    public final String name;

    public Hello(int version, String app, String name)
    {
      this.version = version;
      this.app = app;
      this.name = name;
    }
  }

  public static final class Battery
  {
    public final int level;
    public final boolean charging;

    public Battery(int level, boolean charging)
    {
      this.level = level;
      this.charging = charging;
    }
  }

  public static Message hello(String app, String name)
  {
    Map<String, Object> o = new LinkedHashMap<>();
    o.put("v", Protocol.VERSION);
    o.put("app", app);
    o.put("name", name);
    return Message.json(Protocol.HELLO, Json.write(o));
  }

  public static Hello parseHello(Message m) throws ProtocolException
  {
    Map<String, Object> o = object(m, Protocol.HELLO);
    int v = Json.getInt(o, "v", -1);
    if (v < 0)
      throw new ProtocolException("hello without version");
    return new Hello(v, Json.getString(o, "app", ""), Json.getString(o, "name", ""));
  }

  public static Message battery(int level, boolean charging)
  {
    Map<String, Object> o = new LinkedHashMap<>();
    o.put("level", level);
    o.put("charging", charging);
    return Message.json(Protocol.BATTERY, Json.write(o));
  }

  public static Battery parseBattery(Message m) throws ProtocolException
  {
    Map<String, Object> o = object(m, Protocol.BATTERY);
    int level = Json.getInt(o, "level", -1);
    if (level < 0 || level > 100)
      throw new ProtocolException("bad battery level " + level);
    return new Battery(level, Json.getBoolean(o, "charging", false));
  }

  /// Liveness check from the phone; the head unit answers with {@link #pong} carrying the same time.
  public static Message ping(long time)
  {
    return Message.json(Protocol.PING, "{\"t\":" + time + "}");
  }

  public static Message pong(long time)
  {
    return Message.json(Protocol.PONG, "{\"t\":" + time + "}");
  }

  public static long parseTime(Message m) throws ProtocolException
  {
    if (m.type != Protocol.PING && m.type != Protocol.PONG)
      throw new ProtocolException("not a ping/pong: " + m);
    return Json.getLong(Json.parseObject(m.text()), "t", 0);
  }

  private static Map<String, Object> object(Message m, int type) throws ProtocolException
  {
    if (m.type != type)
      throw new ProtocolException("expected " + Protocol.typeName(type) + ", got " + m);
    return Json.parseObject(m.text());
  }
}
