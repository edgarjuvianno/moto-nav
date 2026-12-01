// Moto Nav phone shroud v2: v6 body with a printed 21 mm ball, either on the back plate or on a slide-on quick release.
part = "assembly";
explode = 35;

// Phone and screen seal
phone_len = 159.0;
phone_hgt = 76.0;
phone_thk = 8.5;
fit = 0.6;
trim_leg = 1.2;
trim_depth = 5.0;
trim_squeeze = 0.2;
flange_t = 1.6;
window_r = 6.0;
window_overlap_long = 4.0;
window_overlap_left = 9.5;
window_overlap_right = 9.5;
gasket_thk = max(flange_t + trim_leg - trim_squeeze - 2.2, 0);

// Body
wall = 2.4;
end_wall = 6.0;
front_thk = 2.2;
ledge = 3.0;
corner_r = 8.0;
side_room = 8.0;
top_clear = 2.5;
air_gap = 6.0;

// Cooling
intake_len = 20.0;
intake_gap = 3.2;
intake_slit = 3.2;
exhaust_count = 6;
exhaust_w = 20.0;
exhaust_h = 3.0;
exhaust_top_gap = 9.0;
drain_d = 2.5;
drain_count = 6;

// Step-down pod
buck_len = 30.0;
buck_wid = 18.0;
buck_hgt = 6.5;
pod_wall = 4.0;
pod_screw_pilot = 1.7;
pod_screw_clear = 2.4;
pod_screw_depth = 6.0;
pod_clear = 1.0;
pod_extra_len = 6.0;
pod_lid_thk = 2.0;
pod_wire_d = 4.5;
usb_pass_d = 4.5;

// Visor
visor_len = 15.0;
visor_thk = 2.4;
wing_drop = 30.0;
wing_t = 3.0;
hood_r = 8.0;

// Back plate joint
plate_clear = 0.25;
frame_w = 2.0;
frame_d = 2.0;
boss_d = 6.5;
mid_boss_d = 5.5;
boss_screw_pilot = 2.0;
boss_screw_clear = 2.9;
boss_inset = 6.0;
rim_w = 4.0;
rim_h = 2.0;

// Quick release: a dovetail tongue on the back plate slides down into the base and a side arm snaps over it
qr_pad_t = 2.0;
dt_len = 50.0;
dt_root_w = 20.0;
dt_tip_w = 26.0;
dt_h = 5.0;
dt_clear = 0.25;
dt_floor_clear = 0.3;
dt_chamfer = 1.0;
entry_flare = 1.5;
base_w = 48.0;
base_stop = 4.0;
base_top = 1.5;
base_floor = 6.0;
base_drain_w = 4.0;
arm_slot_x = 17.0;
arm_slot_w = 1.5;
arm_root = 10.0;
tab_out = 5.0;
tab_h = 8.0;
hook_in = 1.3;
hook_t = 2.5;
hook_len = 4.5;
hook_from_top = 8.0;
notch_clear = 0.3;

// 21 mm ball for a double-socket arm (e.g. Motowolf). Without the quick release it sits on a pad
// on the back plate, with an M5 countersunk bolt through its axis and a nut sunk in its tip.
quick_release = false;
ball_d = 21.0;
ball_neck_d = 14.0;
ball_stand = 18.0;
neck_fillet = 3.0;
ball_pad_w = 36.0;
ball_pad_h = 40.0;
ball_pad_t = 4.0;
ball_pad_r = 6.0;
plate_ball_stand = 19.5;
bolt_d = 5.4;
bolt_csk_d = 10.6;
nut_af = 8.0;
nut_pocket = 6.0;

$fn = 48;

in_len = phone_len + 2 * fit;
in_hgt = phone_hgt + 2 * fit;
in_thk = phone_thk + fit + gasket_thk;
W = in_len + 2 * side_room + 2 * end_wall;
H = in_hgt + 2 * wall + top_clear;
D = front_thk + in_thk + air_gap + wall;
x_phone = end_wall + side_room;
x_phone_end = x_phone + in_len;
y_phone = front_thk;
y_rear = front_thk + in_thk;
y_back = y_rear + air_gap;
mid_z = wall + in_hgt / 2;

ch_d = dt_h + dt_floor_clear;
base_h = base_stop + dt_len + base_top;
base_t = ch_d + base_floor;
base_z0 = H - exhaust_top_gap - exhaust_h - 2.5 - base_h;
hook_z = base_stop + dt_len - hook_from_top;
ball_z = base_h / 2;
ball_tip = D + ball_pad_t + plate_ball_stand + ball_d / 2;

module along_y(p, d, h)
{
  translate(p) rotate([-90, 0, 0]) cylinder(d = d, h = h);
}

// Extrudes a 2D shape drawn in (x, z) along +y, from y0 to y0 + h.
module on_back(y0, h)
{
  translate([0, y0 + h, 0]) rotate([90, 0, 0]) linear_extrude(h) children();
}

module rbox(size, r)
{
  hull()
    for (x = [r, size[0] - r], z = [r, size[2] - r])
      translate([x, 0, z]) rotate([-90, 0, 0]) cylinder(r = r, h = size[1]);
}

win_x0 = x_phone + fit + window_overlap_left;
win_x1 = x_phone + fit + phone_len - window_overlap_right;
win_z0 = wall + fit + window_overlap_long;
win_z1 = wall + fit + phone_hgt - window_overlap_long;

module window2d(r)
{
  offset(r = r) offset(delta = -window_r) translate([win_x0, win_z0]) square([win_x1 - win_x0, win_z1 - win_z0]);
}

module window_cut()
{
  translate([0, front_thk + 1, 0]) rotate([90, 0, 0]) linear_extrude(front_thk + 2) window2d(window_r);
  intersection()
  {
    translate([0, front_thk + 0.01, 0]) rotate([90, 0, 0]) linear_extrude(front_thk - flange_t + 0.01)
      window2d(window_r + trim_depth + 0.5);
    translate([end_wall, -1, wall - 0.6]) cube([W - 2 * end_wall, front_thk + 2, H - 2 * wall + 1.2]);
  }
}

module inner_cavity()
{
  translate([end_wall, y_phone, wall]) cube([W - 2 * end_wall, in_thk + air_gap, H - 2 * wall]);
  window_cut();
}

module phone_ledges()
{
  for (x = [x_phone - 0.01, x_phone_end - ledge + 0.01])
    translate([x, y_rear - 0.01, wall]) cube([ledge, 1.5, H - wall]);
  translate([x_phone, y_rear - 0.01, wall - 0.01]) cube([in_len, 1.5, ledge]);
  for (x = [end_wall - 0.01, x_phone_end])
    translate([x, y_phone - 0.01, wall - 0.01]) cube([side_room + 0.01, 1.2, H - wall]);
}

module intake_slots()
{
  x_start = x_phone + 12;
  x_end = x_phone_end - 12;
  n = floor((x_end - x_start + intake_gap) / (intake_len + intake_gap));
  span = n * intake_len + (n - 1) * intake_gap;
  x0 = (x_start + x_end) / 2 - span / 2;
  sw = min(intake_slit, air_gap - 1.6);
  for (i = [0 : n - 1])
    hull()
      for (dx = [sw / 2, intake_len - sw / 2])
        translate([x0 + i * (intake_len + intake_gap) + dx, y_rear + air_gap / 2, -1]) cylinder(d = sw, h = wall + 2);
}

module drains()
{
  for (i = [0 : drain_count - 1])
    translate([x_phone + 12 + i * (in_len - 24) / (drain_count - 1), y_phone + in_thk / 2, -1]) cylinder(d = drain_d, h = wall + 2);
  for (x = [end_wall + side_room / 2, x_phone_end + side_room / 2])
    translate([x, y_phone + in_thk / 2, -1]) cylinder(d = drain_d, h = wall + 2);
}

module back_outline2d()
{
  offset(r = corner_r) offset(delta = -corner_r) square([W, H]);
}

module back_rim()
{
  on_back(D - 0.01, rim_h + 0.01)
    difference()
    {
      back_outline2d();
      offset(delta = -rim_w) back_outline2d();
    }
}

exh_z1 = H - exhaust_top_gap;
exh_z0 = exh_z1 - exhaust_h;

module rear_vents()
{
  for (i = [0 : exhaust_count - 1])
    hull()
      for (dx = [-exhaust_w / 2 + exhaust_h / 2, exhaust_w / 2 - exhaust_h / 2])
        along_y([x_phone + 12 + exhaust_w / 2 + i * (in_len - 24 - exhaust_w) / (exhaust_count - 1) + dx, y_back - 1, exh_z0 + exhaust_h / 2], exhaust_h, wall + 2);
}

pod_in_w = buck_wid + 2 * pod_clear;
pod_in_tall = buck_len + pod_extra_len + 2 * pod_clear;
pod_in_d = buck_hgt + 2.0;
pod_x1 = x_phone_end + 3.5;
pod_x0 = pod_x1 - pod_in_w;
pod_z1 = mid_z + 16.5;
pod_z0 = pod_z1 - pod_in_tall;
pod_corners = [for (x = [pod_x0 - pod_wall / 2, pod_x1 + pod_wall / 2], z = [pod_z0 - pod_wall / 2, pod_z1 + pod_wall / 2]) [x, z]];

module pod_shape2d()
{
  offset(r = pod_wall / 2) offset(delta = pod_wall / 2) translate([pod_x0, pod_z0]) square([pod_in_w, pod_in_tall]);
}

module pod_body()
{
  on_back(D - 0.01, pod_in_d + 0.01) pod_shape2d();
}

module pod_cuts()
{
  translate([pod_x0, D, pod_z0]) cube([pod_in_w, pod_in_d + 1, pod_in_tall]);
  for (c = pod_corners)
    along_y([c[0], D + pod_in_d - pod_screw_depth, c[1]], pod_screw_pilot, pod_screw_depth + 1);
  translate([pod_x0 + pod_in_w / 2, D + pod_in_d / 2, pod_z0 - pod_wall - 1]) cylinder(d = pod_wire_d, h = pod_wall + 2);
  along_y([pod_x1 - usb_pass_d / 2 - 0.5, y_back - 1, mid_z], usb_pass_d, wall + 2);
}

module pod_lid2d()
{
  difference()
  {
    pod_shape2d();
    for (c = pod_corners)
      translate(c) circle(d = pod_screw_clear);
  }
}

module visor()
{
  ri = max(hood_r - wing_t, 0.5);
  intersection()
  {
    translate([0, 0.01, 0]) rotate([90, 0, 0]) linear_extrude(visor_len + 0.01)
      difference()
      {
        offset(r = hood_r) offset(delta = -hood_r) translate([0, -wing_drop - hood_r]) square([W, wing_drop + hood_r + visor_thk]);
        offset(r = ri) offset(delta = -ri) translate([wing_t, -wing_drop - hood_r - 1]) square([W - 2 * wing_t, wing_drop + hood_r + 1]);
      }
    translate([-1, 0, 0]) rotate([90, 0, 90]) linear_extrude(W + 2)
      polygon(concat([[0.02, visor_thk + 1], [-visor_len, visor_thk + 1]],
                     [for (a = [0 : 3 : 90]) [-visor_len * cos(a), -wing_drop * sin(a)]],
                     [[0.02, -wing_drop]]));
  }
}

// --- Quick release and ball socket, in the mount's own frame: x across from the centre, y out from the pad, z up from the base bottom.

module qr_place()
{
  translate([W / 2, D + qr_pad_t, base_z0]) children();
}

module dovetail_profile(root, tip, h)
{
  polygon([[-root / 2, 0], [root / 2, 0], [tip / 2, h], [-tip / 2, h]]);
}

module qr_pad()
{
  on_back(D - 0.01, qr_pad_t + 0.01)
    offset(r = 5) offset(delta = -5) translate([W / 2 - base_w / 2 - 3, base_z0 - 1]) square([base_w + 6, base_h + 2]);
}

module tongue()
{
  difference()
  {
    hull()
    {
      translate([0, -0.01, base_stop]) linear_extrude(0.01) dovetail_profile(dt_root_w - 2 * dt_chamfer, dt_tip_w - 2 * dt_chamfer, dt_h + 0.01);
      translate([0, -0.01, base_stop + dt_chamfer]) linear_extrude(dt_len - dt_chamfer) dovetail_profile(dt_root_w, dt_tip_w, dt_h + 0.01);
    }
    translate([dt_root_w / 2 + dt_clear - hook_in - notch_clear, -1, hook_z - notch_clear])
      cube([dt_tip_w, 1 + hook_t + notch_clear, hook_len + notch_clear + 1.0]);
  }
}

module channel2d(grow)
{
  dovetail_profile(dt_root_w + 2 * dt_clear + 2 * grow, dt_tip_w + 2 * dt_clear + 2 * grow, dt_h);
  translate([-(dt_tip_w + 2 * dt_clear) / 2 - grow, dt_h - 0.01]) square([dt_tip_w + 2 * dt_clear + 2 * grow, dt_floor_clear + 0.01]);
}

// Ball pointing along +y, its neck rising from y0, centred on x = z = 0.
module ball(y0, stand)
{
  translate([0, y0 + stand, 0]) sphere(d = ball_d, $fn = 96);
  along_y([0, y0 - 0.01, 0], ball_neck_d, stand);
  translate([0, y0 - 0.01, 0]) rotate([-90, 0, 0])
    cylinder(d1 = ball_neck_d + 2 * neck_fillet, d2 = ball_neck_d, h = neck_fillet + 0.01);
}

module plate_ball()
{
  on_back(D - 0.01, ball_pad_t + 0.01)
    offset(r = ball_pad_r) offset(delta = -ball_pad_r)
      translate([W / 2 - ball_pad_w / 2, mid_z - ball_pad_h / 2]) square([ball_pad_w, ball_pad_h]);
  translate([W / 2, 0, mid_z]) ball(D + ball_pad_t, plate_ball_stand);
}

module plate_ball_bolt()
{
  along_y([W / 2, y_back - 1, mid_z], bolt_d, ball_tip - y_back + 2);
  translate([W / 2, y_back - 0.01, mid_z]) rotate([-90, 0, 0]) cylinder(d1 = bolt_csk_d, d2 = bolt_d, h = (bolt_csk_d - bolt_d) / 2);
  translate([W / 2, ball_tip - nut_pocket, mid_z]) rotate([-90, 0, 0]) rotate([0, 0, 30])
    cylinder(d = nut_af / cos(30) + 0.4, h = nut_pocket + 1, $fn = 6);
}

module hook()
{
  x_arm = arm_slot_x + arm_slot_w + 0.1;
  x_tip = (dt_root_w + 2 * dt_clear) / 2 - hook_in;
  translate([0, hook_t, 0]) rotate([90, 0, 0]) linear_extrude(hook_t)
    polygon([[x_arm, hook_z], [x_tip, hook_z], [x_tip, hook_z + 1.0], [x_tip + 2.5, hook_z + hook_len], [x_arm, hook_z + hook_len]]);
}

module base()
{
  difference()
  {
    union()
    {
      translate([-base_w / 2, 0, 0]) cube([base_w, base_t, base_h]);
      translate([base_w / 2 - 0.01, 0, base_h - tab_h]) cube([tab_out + 0.01, base_t, tab_h]);
    }
    translate([0, -0.01, base_stop]) linear_extrude(base_h) channel2d(0);
    hull()
    {
      translate([0, -0.01, base_h - 3]) linear_extrude(0.01) channel2d(0);
      translate([0, -0.01, base_h + 0.01]) linear_extrude(0.01) channel2d(entry_flare);
    }
    translate([-base_drain_w / 2, -1, -1]) cube([base_drain_w, ch_d + 1, base_stop + 2]);
    translate([arm_slot_x, -1, arm_root]) cube([arm_slot_w, base_t + 2, base_h + 1]);
    translate([(dt_root_w + 2 * dt_clear) / 2 - 0.5, -1, hook_z - 0.5]) cube([arm_slot_x - (dt_root_w + 2 * dt_clear) / 2 + 1, 1 + hook_t + 0.3, hook_len + 1]);
  }
  hook();
  translate([0, 0, ball_z]) ball(base_t, ball_stand);
}

// --- Body parts

module shell()
{
  difference()
  {
    union()
    {
      difference()
      {
        rbox([W, D, H], corner_r);
        inner_cavity();
      }
      phone_ledges();
      if (quick_release)
      {
        qr_pad();
        qr_place() tongue();
      }
      else
        plate_ball();
      pod_body();
      back_rim();
    }
    intake_slots();
    drains();
    pod_cuts();
    rear_vents();
    if (!quick_release)
      plate_ball_bolt();
  }
}

op_x0 = end_wall;
op_x1 = W - end_wall;
op_z0 = wall;
op_z1 = H - wall;
boss_pts = [for (x = [end_wall + side_room / 2, W - end_wall - side_room / 2], z = [op_z0 + boss_inset, op_z1 - boss_inset]) [x, z]];
mid_pts = [[W / 2, op_z0 + 3.5], [W / 2, op_z1 - 3.5]];

module rear_opening(c)
{
  translate([op_x0 + c, y_back - 0.01, op_z0 + c]) cube([op_x1 - op_x0 - 2 * c, D + 50, op_z1 - op_z0 - 2 * c]);
}

module plate_frame()
{
  difference()
  {
    translate([op_x0, y_back - frame_d, op_z0]) cube([op_x1 - op_x0, frame_d - 0.02, op_z1 - op_z0]);
    translate([op_x0 + frame_w, y_back - frame_d - 1, op_z0 + frame_w]) cube([op_x1 - op_x0 - 2 * frame_w, frame_d + 2, op_z1 - op_z0 - 2 * frame_w]);
  }
}

module bosses()
{
  for (b = boss_pts)
    along_y([b[0], y_phone + 1.3, b[1]], boss_d, y_back - y_phone - 1.3 - 0.02);
  for (m = mid_pts)
    hull()
    {
      along_y([m[0], y_rear + 0.3, m[1]], mid_boss_d, y_back - y_rear - 0.3 - 0.02);
      translate([m[0] - mid_boss_d / 2, y_rear + 0.3, m[1] < mid_z ? op_z0 - 0.01 : m[1]])
        cube([mid_boss_d, y_back - y_rear - 0.3 - 0.02, m[1] < mid_z ? m[1] - op_z0 + 0.01 : op_z1 - m[1] + 0.01]);
    }
}

module boss_holes(pilot)
{
  for (b = boss_pts)
    if (pilot)
      along_y([b[0], y_back - 9, b[1]], boss_screw_pilot, 9.01);
    else
      along_y([b[0], y_back - 1, b[1]], boss_screw_clear, D - y_back + 3);
  for (m = mid_pts)
    if (pilot)
      along_y([m[0], y_back - 5, m[1]], boss_screw_pilot, 5.01);
    else
      along_y([m[0], y_back - 1, m[1]], boss_screw_clear, D - y_back + 3);
}

module front_body()
{
  difference()
  {
    union()
    {
      difference()
      {
        shell();
        rear_opening(0);
      }
      plate_frame();
      bosses();
      translate([0, 0, H - visor_thk]) visor();
    }
    boss_holes(true);
  }
}

module back_plate()
{
  difference()
  {
    intersection()
    {
      shell();
      rear_opening(plate_clear);
    }
    boss_holes(false);
  }
}

module ghosts()
{
  color("dimgray", 0.6) translate([x_phone + fit, y_phone + gasket_thk, wall + fit]) cube([phone_len, phone_thk, phone_hgt]);
  color("black")
    translate([0, flange_t + trim_leg, 0]) rotate([90, 0, 0]) linear_extrude(flange_t + 2 * trim_leg)
      difference()
      {
        window2d(window_r + trim_depth - 1);
        window2d(window_r);
      }
}

if (part == "front")
  translate([0, 0, H]) rotate([180, 0, 0]) front_body();
else if (part == "back")
  translate([0, 0, -y_back]) rotate([90, 0, 0]) back_plate();
else if (part == "pod_lid")
  translate([-pod_x0, -pod_z0, 0]) linear_extrude(pod_lid_thk) pod_lid2d();
else if (part == "qr_base")
  rotate([90, 0, 0]) base();
else if (part == "qr_test")
  translate([0, 0, qr_pad_t]) rotate([90, 0, 0])
  {
    translate([-base_w / 2 - 3, -qr_pad_t, -1]) cube([base_w + 6, qr_pad_t, base_h + 2]);
    tongue();
  }
else if (part == "clash_tongue")
  intersection()
  {
    tongue();
    base();
  }
else if (part == "ball_section")
  difference()
  {
    color("whitesmoke") back_plate();
    translate([W / 2, -1, -1]) cube([W, 100, H + 2]);
  }
else if (part == "mount_section")
  difference()
  {
    union()
    {
      color("lightsteelblue") tongue();
      color("dimgray") base();
    }
    translate([-50, -50, hook_z + hook_len / 2]) cube([100, 100, 100]);
  }
else
{
  color("lightsteelblue") front_body();
  translate([0, explode, 0])
  {
    color("whitesmoke") back_plate();
    color("lightsteelblue") on_back(D + pod_in_d, pod_lid_thk) pod_lid2d();
    if (quick_release)
      qr_place() translate([0, explode / 2, 0]) color("dimgray") base();
    else
      // Bolt ghost, drawn pulled back out of its hole by explode.
      color("silver") translate([W / 2, y_back - 0.6 - explode * 1.2, mid_z]) rotate([-90, 0, 0])
      {
        cylinder(d1 = 9.6, d2 = 5, h = 2.8);
        cylinder(d = 5, h = 35);
      }
  }
  ghosts();
}
