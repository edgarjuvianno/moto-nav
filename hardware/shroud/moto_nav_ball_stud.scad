// Bolt-on 21 mm ball for the v6 back plate's mount pad, for a double-socket arm (e.g. Motowolf).
// An M6 × 35 (or 1/4"-20 × 1-3/8") socket head bolt goes in from the ball's tip, through the neck,
// into the heat-set insert in the pad. A skirt round the pad keeps the ball from turning.
part = "stud";

// The v6 mount pad (see moto_nav_shroud.scad)
pad_w = 36.0;
pad_h = 40.0;
pad_r = 6.0;

ball_d = 21.0;
neck_d = 14.0;
neck_fillet = 3.0;
ball_stand = 20.0;
cap_t = 3.0;
skirt_t = 2.0;
skirt_h = 3.0;
skirt_clear = 0.3;
bolt_clear_d = 6.8;
head_d = 10.8;
head_pocket = 7.0;

$fn = 64;

ball_c = cap_t + ball_stand;
ball_tip = ball_c + ball_d / 2;

module pad2d(grow)
{
  offset(r = pad_r + grow) offset(delta = -pad_r) square([pad_w, pad_h], center = true);
}

// Local frame: z along the ball's axis, z = 0 on the pad's face.
module stud()
{
  difference()
  {
    union()
    {
      translate([0, 0, -skirt_h]) linear_extrude(skirt_h + cap_t) pad2d(skirt_clear + skirt_t);
      translate([0, 0, ball_c]) sphere(d = ball_d, $fn = 96);
      cylinder(d = neck_d, h = ball_c);
      translate([0, 0, cap_t - 0.01]) cylinder(d1 = neck_d + 2 * neck_fillet, d2 = neck_d, h = neck_fillet + 0.01);
    }
    translate([0, 0, -skirt_h - 1]) linear_extrude(skirt_h + 1) pad2d(skirt_clear);
    translate([0, 0, -skirt_h - 1]) cylinder(d = bolt_clear_d, h = ball_tip + skirt_h + 2);
    translate([0, 0, ball_tip - head_pocket]) cylinder(d = head_d, h = head_pocket + 1);
  }
}

// The printed v6 back plate, put back in its assembled place (pad face at y = 28.6).
module v6_back()
{
  rotate([-90, 0, 0]) translate([0, 0, 17.7]) import("stl/moto_nav_shroud_back.stl");
}

module on_pad()
{
  translate([188.2 / 2, 20.1 + 8.5, 36.5]) rotate([-90, 0, 0]) children();
}

// Prints skirt down, ball up.
if (part == "stud")
  translate([0, 0, skirt_h]) stud();
else if (part == "clash")
  intersection()
  {
    v6_back();
    on_pad() stud();
  }
else if (part == "section")
  difference()
  {
    union()
    {
      color("whitesmoke") v6_back();
      color("dimgray") on_pad() stud();
      color("silver") on_pad() translate([0, 0, -8.5]) cylinder(d = 6.35, h = 8.5 + ball_tip - head_pocket);
    }
    translate([188.2 / 2, -1, -1]) cube([200, 100, 100]);
  }
else
{
  color("whitesmoke") v6_back();
  color("dimgray") on_pad() translate([0, 0, 15]) stud();
}
