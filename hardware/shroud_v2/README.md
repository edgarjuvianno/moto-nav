# Moto Nav phone shroud v2

The v6 shroud body (see [`../shroud`](../shroud)) with a **printed 21 mm ball on the back plate**, for a double-socket arm such as the Motowolf one. The ball replaces v6's brass 1/4" insert and bought ball head. An M5 bolt runs through the ball's axis and clamps it to the plate.

<p>
  <img src="renders/front.png" width="49%" alt="Front"/>
  <img src="renders/back.png" width="49%" alt="Back with the ball"/>
</p>
<p>
  <img src="renders/exploded.png" width="49%" alt="Back plate lifted off the body"/>
  <img src="renders/ball_section.png" width="49%" alt="Cut through the ball: countersunk bolt and nut pocket"/>
</p>

**Status: not printed or tested yet.** Check the ball in your arm's socket before the first ride.

The body, screen seal, cooling and step-down pod are unchanged from v6; read its README for those.

## The ball

- 21 mm ball on a 14 mm neck with a fillet at the root, centred on the back plate. Its centre stands 19.5 mm off a 36 × 40 × 4 mm pad, so the arm's socket can tilt without hitting the plate.
- An **M5 × 35 countersunk bolt** goes in from inside the plate, through the neck, into an **M5 nut** sunk in a hex pocket at the ball's tip. The head sits flush in a countersink, so nothing sticks into the air channel behind the phone.
- The ball prints upright, so the neck is loaded across its layers. The bolt keeps those layers squeezed together and carries the bending in steel. With it the printed neck is only the outer shape.
- To take the shroud off the bike, loosen the arm's knob and pull the ball out. The arm stays on the crossbar clamp.

## Parts to print

All in **ASA**, 0.2 mm layers, no supports, in an enclosed printer.

| File | Qty | Orientation | Settings |
| --- | --- | --- | --- |
| `stl/moto_nav_shroud_v2_front.stl` | 1 | Roof down (already oriented) | 4 walls, 30% infill, 5 mm brim |
| `stl/moto_nav_shroud_v2_back.stl` | 1 | Inside face down (already oriented), ball up | **6 walls, 100% infill**, 5 mm brim |
| `stl/moto_nav_shroud_v2_pod_lid.stl` | 1 | Flat | 4 walls, 30% infill |

Use 5 top and 5 bottom layers. The back plate is so thin that 100% infill costs little extra time, and it makes the ball, neck and pad solid, so the arm can clamp the ball hard without crushing a hollow core.

## Other parts

Everything from the v6 list **except** the brass 1/4"-20 insert and the ball head base or crab clamp, plus:

| Part | Qty |
| --- | --- |
| Motowolf double-socket arm for 21 mm balls, and a crossbar clamp with a 21 mm ball | 1 each |
| M5 × 35 countersunk hex socket bolt (ISO 10642 / DIN 7991), steel | 1 |
| M5 hex nut (8 mm across flats, 4 mm thick) | 1 |
| Blue threadlocker | a drop |

## Assembly

1. Put the M5 nut into the hex pocket at the ball's tip.
2. Put a thin bead of silicone under the bolt's head, push the bolt in from the inside of the back plate and tighten it with a hex key while the pocket holds the nut. Use a drop of blue threadlocker. Tighten it firmly, but stop before the plastic around the head starts to crush.
3. Build the shroud as in v6, steps 2–7.
4. Put one end of the arm on the crossbar clamp's ball and the other on the shroud's ball, set the angle and tighten the arm's knob.

## Fitting your parts

Measure first, then change the parameters at the top of `moto_nav_shroud_v2.scad`:

| Parameter | Default | What to measure or tune |
| --- | --- | --- |
| `ball_d` | 21 | The ball the arm is made for. Measure the arm's other ball with calipers |
| `ball_neck_d` | 14 | Neck under the ball. Must be smaller than the arm socket's opening, with room to tilt |
| `plate_ball_stand` | 19.5 | Ball centre to the pad. Changing it changes the bolt length you need |
| `ball_pad_t` | 4 | Pad under the ball |
| `bolt_d`, `bolt_csk_d`, `nut_af`, `nut_pocket` | 5.4, 10.6, 8, 6 | Bolt hole, countersink, nut size and pocket depth |

To export the parts again:

```bash
for p in front back pod_lid; do openscad -o stl/moto_nav_shroud_v2_$p.stl -D "part=\"$p\"" moto_nav_shroud_v2.scad; done
```

Open the file in OpenSCAD and press F5 to see the assembly; `explode` lifts the back plate off. `part="ball_section"` cuts the back plate through the ball.

## Quick release variant

The file also keeps a slide-on quick release, switched off by default. With `quick_release = true` the back plate gets a dovetail tongue instead of the ball, and a separate base carries the ball and a snap latch. The shroud then comes off without touching the arm's angle. The ball on that base has no bolt, and the extra 13 mm of base makes its lever longer, so it is weaker than the default. Export its parts with:

```bash
for p in back qr_base qr_test; do openscad -o stl/moto_nav_shroud_v2_qr_$p.stl -D quick_release=true -D "part=\"$p\"" moto_nav_shroud_v2.scad; done
```

## Before the first ride

- Tighten the arm's knob only until the shroud doesn't move when you push its top edge hard; cranking it further only dents the plastic.
- After clamping, look for white stress marks or cracks on the ball.
- After the first ride, check that the arm's knob is still tight, and look for cracks where the neck meets the pad and the ball.
