package id.moto.link.protocol;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BatteryMessageTest
{
  @Test
  public void internetFlagRoundTrips() throws Exception
  {
    assertEquals(1, Messages.parseBattery(Messages.battery(80, true, 1)).internet);
    assertEquals(0, Messages.parseBattery(Messages.battery(80, true, 0)).internet);
  }

  @Test
  public void internetIsUnknownWhenAbsent() throws Exception
  {
    assertEquals(-1, Messages.parseBattery(Messages.battery(80, false)).internet);
    assertEquals(-1, Messages.parseBattery(Messages.battery(80, false, -1)).internet);
    assertEquals(-1, Messages.parseBattery(Messages.battery(50, false, 3, "5G")).internet);
  }
}
