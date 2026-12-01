package id.moto.link.protocol;

import java.util.UUID;

/// Constants of the Moto Link protocol. The head unit (Moto Nav) is the GATT server, the phone is the client.
public final class Protocol
{
  /// Major protocol version. Peers with a different version don't exchange anything but hello.
  public static final int VERSION = 1;

  // The last six bytes spell "\0MotoL" in ASCII.
  public static final UUID SERVICE = UUID.fromString("8d3f0001-6b2a-4e1c-9b7e-004d6f746f4c");
  /// Phone → head unit, write with response.
  public static final UUID TO_HEAD = UUID.fromString("8d3f0002-6b2a-4e1c-9b7e-004d6f746f4c");
  /// Head unit → phone, notify.
  public static final UUID TO_PHONE = UUID.fromString("8d3f0003-6b2a-4e1c-9b7e-004d6f746f4c");
  public static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

  public static final int DEFAULT_MTU = 23;
  public static final int REQUEST_MTU = 517;
  /// ATT caps an attribute value at 512 bytes.
  public static final int MAX_PACKET = 512;
  /// Bigger messages are a bug on the sending side; the receiver drops them.
  public static final int MAX_MESSAGE = 64 * 1024;

  // Message types, see the design page. Only hello, ping, pong and battery exist in M1.
  public static final int HELLO = 0x01;
  public static final int PING = 0x02;
  public static final int PONG = 0x03;
  public static final int BATTERY = 0x40;

  private Protocol() {}

  /// Largest packet that fits one notification or write for the negotiated ATT MTU.
  public static int packetSize(int mtu)
  {
    return Math.max(DEFAULT_MTU - 3, Math.min(MAX_PACKET, mtu - 3));
  }

  public static boolean isCompatible(int version)
  {
    return version == VERSION;
  }

  public static String typeName(int type)
  {
    switch (type)
    {
    case HELLO: return "hello";
    case PING: return "ping";
    case PONG: return "pong";
    case BATTERY: return "battery";
    default: return String.format("0x%02x", type);
    }
  }
}
