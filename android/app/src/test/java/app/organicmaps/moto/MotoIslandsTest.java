package app.organicmaps.moto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.nio.file.Files;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

public class MotoIslandsTest
{
  @Test
  public void groupsByProvince()
  {
    assertEquals(MotoIslands.JAWA, MotoIslands.of("Indonesia_DKI_Jakarta"));
    assertEquals(MotoIslands.JAWA, MotoIslands.of("Indonesia_DI_Yogyakarta"));
    assertEquals(MotoIslands.SUMATERA, MotoIslands.of("Indonesia_Kepulauan_Bangka_Belitung"));
    assertEquals(MotoIslands.SULAWESI, MotoIslands.of("Indonesia_Gorontalo"));
    assertEquals(MotoIslands.BALI_NT, MotoIslands.of("Indonesia_Nusa_Tenggara_Timur_1"));
    assertEquals(MotoIslands.MALUKU_PAPUA, MotoIslands.of("Indonesia_Papua_Barat_Daya"));
    assertNull(MotoIslands.of("World"));
    assertNull(MotoIslands.of("Malaysia_Sabah"));
    assertEquals("Jawa Barat 1", MotoIslands.partName("Indonesia_Jawa_Barat_1"));
  }

  /// Every Indonesia part in the shipped countries.json belongs to one island.
  @Test
  public void coversAllParts() throws Exception
  {
    File f = new File("../../data/countries.json");
    String json = new String(Files.readAllBytes(f.toPath()));
    Matcher m = Pattern.compile("\"id\"\\s*:\\s*\"(Indonesia_[^\"]+)\"").matcher(json);
    Map<MotoIslands, Integer> counts = new EnumMap<>(MotoIslands.class);
    while (m.find())
    {
      MotoIslands island = MotoIslands.of(m.group(1));
      assertEquals(m.group(1), true, island != null);
      counts.merge(island, 1, Integer::sum);
    }
    assertEquals(Integer.valueOf(30), counts.get(MotoIslands.JAWA));
    assertEquals(Integer.valueOf(19), counts.get(MotoIslands.SUMATERA));
    assertEquals(Integer.valueOf(8), counts.get(MotoIslands.BALI_NT));
    assertEquals(Integer.valueOf(8), counts.get(MotoIslands.SULAWESI));
    assertEquals(Integer.valueOf(8), counts.get(MotoIslands.KALIMANTAN));
    assertEquals(Integer.valueOf(8), counts.get(MotoIslands.MALUKU_PAPUA));
  }
}
