# Moto Nav phone shroud

A slim, rain-resistant, 3D-printed housing for the head unit phone. The front body is one piece: screen opening, roof, sun visor and side wings. The phone goes in from the back and is closed in by a screwed-on back plate that carries the mount, the exhaust and the step-down pod. The screen is sealed by a U-channel rubber edge trim that the phone presses straight onto, so nothing slides against it and the phone can come out again. The charging cable never runs outside the body.

<p>
  <img src="renders/front.png" width="49%" alt="Front"/>
  <img src="renders/back.png" width="49%" alt="Back"/>
</p>
<p>
  <img src="renders/exploded.png" width="49%" alt="Back plate lifted off the body"/>
  <img src="renders/bottom.png" width="49%" alt="Bottom"/>
</p>

**Status: version 6 (back-loading, rubber trim seal, no fan), not printed or tested yet.** Measure your parts before printing.

It's rain-resistant, not waterproof. Take it with you when you park.

## How it works

- **Size:** about 188 × 85 × 20 mm, plus the 8.5 mm mount pad and step-down pod on the back.
- **Two parts:**
  - The **front body** is one piece: front face with the screen opening, roof, a 15 mm sun visor, side wings that curve 30 mm down the ends, the floor with intake slits, and the end walls. It's open at the back.
  - The **back plate** closes the opening. It carries the exhaust slits, the mount pad with a 1/4"-20 insert, and the step-down pod.
- **Joint:** the plate sits in the rear opening against a 2 mm inner frame and is held by **six M2.5 screws**: four at the corners into bosses in the end rooms, and one each at the top and bottom middle into bosses in the air channel behind the phone. The seam is on the back, facing the windshield. A strip of thin foam tape on the frame seals it.
- **Screen seal:** the front opening has rounded corners (6 mm radius) and a 1.6 mm flange. A U-channel rubber edge trim (about 4 × 5 mm, for 1–2 mm panels) clips onto the flange as one unbroken loop. The phone is laid in from the back, screen down onto the trim, and two strips of EVA foam on its back are squeezed by the back plate, pressing the glass evenly onto the trim. Nothing slides across the trim, so it can't be dragged off.
- **Passive cooling (chimney effect):** air enters through 6 long slits in the floor, rises through a 6 mm channel behind the phone, and leaves through a row of long slits near the top of the back plate.
- **Phone orientation:** USB port on the right. On a Zenfone Max Pro M1 that puts the power and volume buttons on the top edge, where 2.5 mm of free space keeps them from being pressed.
- **Charging:** a Mini560 (5 V) step-down sits in an upright pod on the back plate with a four-screw lid. A cut right-angle micro USB cable runs from the plug through a 4.5 mm hole in the back plate into the pod. The 12 V wires enter under the pod.

## Mounting

The back plate has a 36 × 40 mm rounded pad with a brass 1/4"-20 heat-set insert.

- **Recommended:** a ball head base (a socket for a 17 mm ball with a 1/4" male screw and a rubber pad), fitted onto the 17 mm ball of a clamp in the middle of the crossbar behind the windshield.
- **Alternative:** a metal crab clamp on the crossbar with a short 1/4"-20 male–male stud.
- **For a double-socket arm with 21 mm balls (e.g. Motowolf):** the printed ball stud below.

Use blue threadlocker on the 1/4" thread.

### Ball stud for a 21 mm ball arm

<p>
  <img src="renders/ball_stud.png" width="32%" alt="Ball stud"/>
  <img src="renders/ball_stud_on_plate.png" width="32%" alt="Ball stud above the back plate's pad"/>
  <img src="renders/ball_stud_section.png" width="32%" alt="Cut through the stud, pad and bolt"/>
</p>

`moto_nav_ball_stud.scad` is a 21 mm ball on a 14 mm neck, standing on a cap that fits over the mount pad. The cap's 3 mm skirt wraps the pad's edges, so the ball can't turn on it. An **M6 × 35 socket head bolt** goes in from a pocket in the ball's tip, through the neck, into an **M6 heat-set insert** in the pad. The bolt carries the bending load in steel and keeps the neck's layers pressed together; if the stud ever wears or cracks, only this small part needs reprinting.

M6 heat-set inserts that fit the pad's 9 mm hole (9.5–10 mm outside) are hard to find, so the pad takes an **M6 nylock nut** instead:

1. Thread a plain M6 nut onto a long M6 bolt. Heat the nut with a soldering iron and press it straight down into the hole until its bottom is **7.5 mm** below the pad's face. Its corners melt a hex pocket into the hole's wall. Let it cool and unscrew it.
2. Press the nylock nut cold into the pocket, **nylon side down**, so its top sits about 1.5 mm below the face. The nylon stays clear of the heat, and the stud's M6 × 35 bolt ends about 8.5 mm deep, just through the nylon ring.
3. Grease a bolt, screw it into the nut and fill the space above the nut with steel epoxy, flush with the face. After 24 hours unscrew the bolt and sand the face flat.

The epoxy layer is what keeps the nut from pulling out, so tighten the stud's bolt with the short arm of the hex key, only until the stud doesn't move. M8 isn't worth it: M6 already has a wide margin, and the bigger hole and head pocket would thin the neck and ball.

## Parts to print

| File | Qty | Orientation |
| --- | --- | --- |
| `stl/moto_nav_shroud_front.stl` | 1 | Roof down (already oriented), so the visor and wings print without supports |
| `stl/moto_nav_shroud_back.stl` | 1 | Inside face down (already oriented) |
| `stl/moto_nav_shroud_pod_lid.stl` | 1 | Flat |
| `stl/moto_nav_ball_stud.stl` | 1, for a 21 mm ball arm | Skirt down, ball up (already oriented) |

**Print settings:** ASA (or PETG), 0.2 mm layers, at least 4 walls, 30% infill, no supports. Print the ball stud in ASA with 6 walls and **100% infill**, so the arm can clamp the ball hard without crushing it; its cap bridges over the skirt.

## Other parts

| Part | Qty |
| --- | --- |
| Brass 1/4"-20 heat-set threaded insert, about 9.5–10 mm outside and up to 10 mm long | 1 |
| Ball head base for a 17 mm ball (1/4" male), or a crab clamp plus a 1/4" male–male stud | 1 |
| Or, with the ball stud: an M6 nylock nut (DIN 985) and a plain M6 nut to form its pocket, instead of the 1/4" insert; steel epoxy; an M6 × 35 socket head bolt (DIN 912); and a double-socket arm for 21 mm balls with a crossbar clamp | 1 each |
| M2.5 × 10 self-tapping screws for the back plate (4 corners) | 4 |
| M2.5 × 8 self-tapping screws for the back plate (top and bottom middle) | 2 |
| M2 × 8 self-tapping screws for the pod lid | 4 |
| U-channel rubber edge trim ("karet lis U"), about 4 × 5 mm, for 1–2 mm panels | about 0.5 m |
| EVA foam, about 6–7 mm thick, two strips about 8 × 60 mm | 2 |
| Thin foam tape (1–2 mm) for the back plate seam | about 0.5 m |
| Micro USB cable, right angle, thick, 4-wire (cut, then soldered to the step-down) | 1 |
| Mini560 step-down, **5 V fixed version** (about 30 × 18 mm) | 1 |
| Optional: TVS diode (e.g. SMBJ18A) across the step-down input | 1 |
| 2 × AVSS 0.85 mm² wire, and a waterproof inline holder with a 2.5 A slow-blow (T2.5A) 5 × 20 mm fuse at the bike's power tap | – |
| Neutral-cure silicone for the cable and pod holes | 1 small tube |

## Assembly

1. Heat-set the 1/4"-20 insert into the mount pad on the back plate, flush with its face. For the ball stud, set the M6 nylock nut in instead, as described above.
2. Clip the U-channel rubber trim onto the flange round the front opening, from inside the body. Start at the middle of the bottom edge, work round the rounded corners, and cut it so the ends butt together at the bottom.
3. Plug the right-angle plug into the phone (USB port on the right). Lay the phone into the body from the back, screen down onto the trim.
4. Stick the two EVA foam strips on the back of the phone, near each end.
5. In the pod, solder the micro USB cable (passed through the 4.5 mm hole in the back plate) to the Mini560 output: red to OUT+, black to OUT−, green and white joined together. Pass the 12 V wires in under the pod and solder them to IN+ and IN−. Check the output is 5.0–5.2 V before connecting the phone.
6. Stick the foam tape on the inner frame of the body's rear opening. Put the back plate in and screw it down with the six screws, evenly, so the foam presses the phone onto the trim.
7. Check the phone charges, then seal the cable hole and the wire hole under the pod with silicone. Put a thin bead of silicone round the pod rim and screw its lid on.
8. Screw in the ball head base and clamp it onto the ball. With the ball stud instead: push it over the pad, put the bolt in through the ball's tip and tighten it gently with the short arm of the hex key. Then clamp the arm onto it, tightening the knob only until the shroud doesn't move when you push its top edge hard.

Power the pod from the bike's **ignition-switched (ACC)** line. Put the 2.5 A slow-blow fuse **right at that tap**, and tie the holder to the frame so it can't swing. Switched power also lets Moto Nav's ignition automation know when the bike is on.

To take the phone out, undo the six back plate screws and lift the plate off.

## Keeping it cool without a fan

- A lighter colour or silver vinyl on the roof keeps it cooler; it takes most of the sun.
- Moto Nav shows a heat warning when the battery reaches 43 °C.
- Charging is a big heat source. Limiting the charge level keeps the phone cooler.

## Fitting your parts

Parameters at the top of `moto_nav_shroud.scad`:

| Parameter | Default | What to measure |
| --- | --- | --- |
| `phone_len`, `phone_hgt`, `phone_thk` | 159, 76, 8.5 | The phone, without a case |
| `fit` | 0.6 | Clearance per side |
| `window_overlap_long` | 4 | How far the opening's edge covers the phone's long edges. Keep it inside the black border |
| `window_overlap_left`, `window_overlap_right` | 9.5, 9.5 | The same at each end; measure both |
| `flange_t`, `trim_leg`, `trim_depth`, `trim_squeeze` | 1.6, 1.2, 5, 0.2 | Flange for the rubber trim, its leg thickness and depth, and how much the phone squeezes it |
| `window_r` | 6 | Corner radius of the front opening |
| `side_room` | 8 | Room at each end. Must fit the right-angle plug |
| `top_clear` | 2.5 | Free space above the phone for its buttons |
| `air_gap` | 6 | Cooling channel behind the phone (match the EVA foam thickness) |
| `frame_w`, `frame_d`, `plate_clear` | 2, 2, 0.25 | The inner frame the back plate sits on, and the plate's clearance in the opening |
| `visor_len`, `wing_drop`, `hood_r` | 15, 30, 8 | Visor depth, how far its side wings drop, and its rounded edge |
| `corner_r` | 8 | Corner radius of the body |
| `buck_len`, `buck_wid`, `buck_hgt` | 30, 18, 6.5 | The step-down board |
| `insert_hole_d`, `insert_depth` | 9.0, 10.5 | Hole for the 1/4"-20 insert; use the size from its listing |

The file also keeps earlier variants behind switches (`back_load`, `trim_mode`, `blower_on`, `charger_inside`, `quick_release`, `brow_out`).

To export the parts again:

```bash
openscad -o stl/moto_nav_shroud_front.stl -D 'part="front"' moto_nav_shroud.scad
openscad -o stl/moto_nav_shroud_back.stl -D 'part="back"' moto_nav_shroud.scad
openscad -o stl/moto_nav_shroud_pod_lid.stl -D 'part="pod_lid"' moto_nav_shroud.scad
openscad -o stl/moto_nav_ball_stud.stl moto_nav_ball_stud.scad
```

In `moto_nav_ball_stud.scad`, `part="assembly"` shows the stud above the printed back plate, `part="section"` cuts through it, and `part="clash"` should be empty.

Open the file in OpenSCAD and press F5 to see the assembly. `explode` moves the back plate away so you can see inside.

## Before the first ride

- Check that the trim sits flat all round and the phone presses it evenly.
- Do a shower test with the phone replaced by a folded tissue.
- After the first ride, check that the mount and the back plate screws haven't loosened.
