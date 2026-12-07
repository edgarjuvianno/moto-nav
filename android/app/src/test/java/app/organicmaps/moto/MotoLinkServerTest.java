package app.organicmaps.moto;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotoLinkServerTest
{
  @Test
  public void sendsPinFromLink16()
  {
    assertTrue(MotoLinkServer.sendsPin("1.6.0"));
    assertTrue(MotoLinkServer.sendsPin("1.10"));
    assertTrue(MotoLinkServer.sendsPin("2.0.0"));
    assertFalse(MotoLinkServer.sendsPin("1.5.0"));
    assertFalse(MotoLinkServer.sendsPin("1"));
    assertFalse(MotoLinkServer.sendsPin(""));
    assertFalse(MotoLinkServer.sendsPin("dev"));
  }
}
