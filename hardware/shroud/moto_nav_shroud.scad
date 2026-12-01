part = "assembly";
lift = 0;
explode = 35;

phone_len = 159.0;
phone_hgt = 76.0;
phone_thk = 8.5;
fit = 0.6;
trim_mode = true;
trim_leg = 1.2;
trim_depth = 5.0;
trim_squeeze = 0.2;
flange_t = 1.6;
window_r = 6.0;
window_overlap_long = 4.0;
window_overlap_left = 9.5;
window_overlap_right = 9.5;
window_chamfer = 1.5;
gasket_thk = trim_mode ? max(flange_t + trim_leg - trim_squeeze - 2.2, 0) : 0.0;

wall = 2.4;
end_wall = 6.0;
front_thk = 2.2;
ledge = 3.0;
corner_r = 8.0;

side_room = 8.0;
top_clear = 2.5;
cap_tab_len = 18.0;

mod_len = 35.0;
mod_wid = 17.0;
mod_hgt = 9.5;
pcb_thk = 1.6;
pcb_back_gap = 2.5;
tray_clear = 0.3;
tray_wall = 1.6;
tray_lip = 1.0;
tray_post = 3.0;

blower_size = 50.0;
blower_thk = 15.0;
blower_clear = 0.5;
blower_side_clear = 1.0;
blower_out_w = 20.0;
blower_out_from_left = true;
blower_intake_gap = 4.0;
vhb_thk = 1.0;
blower_front_lip = 0.0;

blower_on = false;
charger_inside = false;
air_gap = 6.0;
intake_w = 4.0;
intake_pitch = 6.0;
exhaust_count = 6;
exhaust_w = 20.0;
exhaust_rows = 1;
exhaust_row_gap = 2.0;
intake_len = 20.0;
intake_gap = 3.2;
intake_slit = 3.2;
top_vents = true;
hood_h = 5.0;
exhaust_h = 3.0;
exhaust_top_gap = 9.0;
brow_out = 0.0;
brow_thk = 2.0;

rear_d = blower_on ? max(pcb_back_gap + pcb_thk + mod_hgt + 1.0, blower_thk + blower_clear + vhb_thk + blower_front_lip + blower_intake_gap)
       : charger_inside ? pcb_back_gap + pcb_thk + mod_hgt + 1.0
       : air_gap;
deep_back = blower_on || charger_inside;

mount_plate_w = 38.0;
mount_plate_h = 56.0;
mount_plate_thk = 2.6;
m6_clear = 6.5;

quick_release = false;
insert_hole_d = 9.0;
insert_depth = 10.5;
insert_boss_d = 20.0;
insert_boss_len = 12.0;
ext_boss_d = 30.0;
ext_boss_len = 8.5;

dt_len = 50.0;
dt_root_w = 20.0;
dt_tip_w = 26.0;
dt_h = 5.0;
dt_clear = 0.3;
notch_from_top = 9.0;
notch_len = 5.5;
notch_depth = 1.6;

base_w = 46.0;
base_stop = 5.0;
base_top_extra = 8.0;
base_floor = 6.0;
arm_slot_x = 16.5;
arm_slot_w = 1.4;
arm_root_z = 15.0;
m6_csk_d = 12.5;

cable_entry = "pod";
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
cable_hole_d = 4.5;
cable_slot_w = 4.0;
cable_slot_h = 5.0;
wire_hole_d = 2.5;
wire_spacing = 4.5;
well_d = 8.5;
well_h = 6.0;
gland_hole_d = 8.2;
drains_on = true;
drain_d = 2.5;
drain_count = 6;

visor_len = 15.0;
visor_r = 8.0;
wing_drop = 30.0;
wing_tab_w = 11.0;
wing_tab_h = 10.0;
wing_tab_t = 2.4;
wing_screw_x = 3.2;
wing_t = 3.0;
hood_r = 8.0;
back_load = true;
plate_clear = 0.25;
frame_w = 2.0;
frame_d = 2.0;
boss_d = 6.5;
boss_screw_pilot = 2.0;
boss_screw_clear = 2.9;
boss_inset = 6.0;
split_above_window = false;
plug_h = 6.0;
plug_clear = 0.3;
z_split_mid = 58.0;
lip_h = 6.0;
lip_inset = 1.2;
lip_clear = 0.25;
split_screw_d = 2.9;
split_screw_pilot = 2.0;
key_w = 2.0;
key_d = 2.0;
key_clear = 0.25;
key_bottom = 3.0;
side_tab_y = 14.0;
side_tab_drop = 50.0;
side_screw_y = 7.0;
side_screw_z = 26.0;
side_screw_clear = 2.9;
side_screw_pilot = 2.0;
side_screw_depth = 5.5;
rim_w = 4.0;
rim_h = 2.0;
mount_pad_w = 36.0;
mount_pad_h = 40.0;
mount_pad_r = 6.0;
cap_thk = 2.4;
cap_skirt = 5.0;
cap_skirt_clear = 0.3;
m3_insert_d = 4.0;
m3_insert_depth = 7.0;
m3_clear = 3.4;

$fn = 48;

in_len = phone_len + 2 * fit;
in_hgt = phone_hgt + 2 * fit;
in_thk = phone_thk + fit + gasket_thk;
W = in_len + 2 * side_room + 2 * end_wall;
H = in_hgt + 2 * wall + top_clear;
D = front_thk + in_thk + rear_d + wall;
x_phone = end_wall + side_room;
x_phone_end = x_phone + in_len;
y_phone = front_thk;
y_rear = front_thk + in_thk;
y_back = y_rear + rear_d;
mid_z = wall + in_hgt / 2;
phone_top = wall + in_hgt;

bl_box = blower_size + 2 * blower_side_clear;
bl_x0 = x_phone_end - bl_box - 4;
bl_y0 = y_back - vhb_thk - blower_thk - blower_clear;
bl_z0 = wall;
bl_top = bl_z0 + bl_box;
bl_out_w = blower_out_w + 2 * blower_side_clear;
bl_out_x0 = blower_out_from_left ? bl_x0 : bl_x0 + bl_box - bl_out_w;

mod_x0 = bl_x0 + bl_box / 2 - mod_len / 2;
mod_z0 = bl_top + 2.0;
pcb_y0 = y_back - pcb_back_gap - pcb_thk;

module along_y(p, d, h)
{
  translate(p) rotate([-90, 0, 0]) cylinder(d = d, h = h);
}

module rbox(size, r)
{
  hull()
    for (x = [r, size[0] - r], z = [r, size[2] - r])
      translate([x, 0, z]) rotate([-90, 0, 0]) cylinder(r = r, h = size[1]);
}

module shell_body()
{
  rbox([W, D, H], corner_r);
}

win_x0 = x_phone + fit + window_overlap_left;
win_x1 = x_phone + fit + phone_len - window_overlap_right;
win_z0 = wall + fit + window_overlap_long;
win_z1 = wall + fit + phone_hgt - window_overlap_long;
z_split = split_above_window ? win_z1 + trim_depth + 1.0 : z_split_mid;

module window_cut()
{
  if (trim_mode)
  {
    translate([0, front_thk + 1, 0]) rotate([90, 0, 0]) linear_extrude(front_thk + 2)
      offset(r = window_r) offset(delta = -window_r) translate([win_x0, win_z0]) square([win_x1 - win_x0, win_z1 - win_z0]);
    intersection()
    {
      translate([0, front_thk + 0.01, 0]) rotate([90, 0, 0]) linear_extrude(front_thk - flange_t + 0.01)
        offset(r = window_r + trim_depth + 0.5) offset(delta = -window_r) translate([win_x0, win_z0]) square([win_x1 - win_x0, win_z1 - win_z0]);
      translate([end_wall, -1, wall - 0.6]) cube([W - 2 * end_wall, front_thk + 2, H - 2 * wall + 1.2]);
    }
  }
  else
    chamfer_window();
}

module chamfer_window()
{
  hull()
  {
    translate([win_x0, front_thk - 0.01, win_z0]) cube([win_x1 - win_x0, 0.02, win_z1 - win_z0]);
    translate([win_x0 - window_chamfer, front_thk - window_chamfer, win_z0 - window_chamfer])
      cube([win_x1 - win_x0 + 2 * window_chamfer, 0.02, win_z1 - win_z0 + 2 * window_chamfer]);
  }
  translate([win_x0 - window_chamfer, -1, win_z0 - window_chamfer])
    cube([win_x1 - win_x0 + 2 * window_chamfer, front_thk - window_chamfer + 1.01, win_z1 - win_z0 + 2 * window_chamfer]);
}

module inner_cavity()
{
  translate([end_wall, y_phone, wall]) cube([W - 2 * end_wall, in_thk + rear_d, H - 2 * wall]);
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

module blower_pocket()
{
  difference()
  {
    translate([bl_x0 - 2, bl_y0, wall - 0.01]) cube([bl_box + 4, y_back - bl_y0 + 0.01, bl_box * 0.6]);
    translate([bl_x0, bl_y0 - 1, bl_z0]) cube([bl_box, blower_thk + blower_clear + 1.01, H]);
  }
}

module blower_exhaust()
{
  translate([bl_out_x0, bl_y0 + 0.2, -1]) cube([bl_out_w, blower_thk, wall + 2]);
}

module module_tray()
{
  tx0 = mod_x0 - tray_clear - tray_wall;
  tz0 = mod_z0 - tray_clear - tray_wall;
  tw = mod_len + 2 * tray_clear + tray_wall;
  th = mod_wid + 2 * tray_clear + 2 * tray_wall;
  ty0 = pcb_y0 - tray_lip;
  difference()
  {
    translate([tx0, ty0, tz0]) cube([tw, y_back - ty0 + 0.01, th]);
    translate([mod_x0 - tray_clear, ty0 - 1, mod_z0 - tray_clear]) cube([mod_len + 2 * tray_clear + 5, y_back - ty0 + 1, mod_wid + 2 * tray_clear]);
  }
  for (x = [mod_x0, mod_x0 + mod_len - tray_post], z = [mod_z0, mod_z0 + mod_wid - tray_post])
    translate([x, pcb_y0 + pcb_thk, z]) cube([tray_post, pcb_back_gap + 0.01, tray_post]);
}

module intake_slots()
{
  x_start = x_phone + 12;
  x_end = blower_on ? bl_x0 - 6 : x_phone_end - 12;
  n = floor((x_end - x_start + intake_gap) / (intake_len + intake_gap));
  span = n * intake_len + (n - 1) * intake_gap;
  x0 = (x_start + x_end) / 2 - span / 2;
  sw = min(intake_slit, rear_d - 1.6);
  for (i = [0 : n - 1])
    hull()
      for (dx = [sw / 2, intake_len - sw / 2])
        translate([x0 + i * (intake_len + intake_gap) + dx, y_rear + rear_d / 2, -1]) cylinder(d = sw, h = wall + 2);
}

module drains()
{
  if (drains_on)
  {
    for (i = [0 : drain_count - 1])
      translate([x_phone + 12 + i * (in_len - 24) / (drain_count - 1), y_phone + in_thk / 2, -1]) cylinder(d = drain_d, h = wall + 2);
    for (x = (deep_back || cable_entry == "pod") ? [end_wall + side_room / 2, x_phone_end + side_room / 2] : [end_wall + side_room / 2])
      translate([x, y_phone + in_thk / 2, -1]) cylinder(d = drain_d, h = wall + 2);
  }
}

cable_x = deep_back ? end_wall + side_room + 6 : x_phone_end + side_room / 2;
cable_y = deep_back ? y_rear + rear_d / 2 : y_phone + in_thk / 2;

module cable_well()
{
  if (cable_entry != "gland" && cable_entry != "slot" && cable_entry != "pod")
  {
    wd = deep_back ? well_d : cable_hole_d + 1.0;
    difference()
    {
      translate([cable_x, cable_y, wall - 0.01]) cylinder(d = wd + (deep_back ? 3.2 : 2.0), h = well_h);
      translate([cable_x, cable_y, wall]) cylinder(d = wd, h = well_h + 1);
    }
  }
}

module cable_hole()
{
  if (cable_entry == "pod")
  {
  }
  else if (cable_entry == "holes")
  {
    for (dx = [-wire_spacing / 2, wire_spacing / 2])
      translate([cable_x + dx, cable_y, -1]) cylinder(d = wire_hole_d, h = wall + 2);
  }
  else if (cable_entry == "slot")
  {
    translate([cable_x, cable_y, -1]) cylinder(d = cable_slot_w, h = wall + cable_slot_h + 1);
    translate([cable_x, cable_y - cable_slot_w / 2, -1]) cube([W - cable_x + 1, cable_slot_w, wall + cable_slot_h + 1]);
  }
  else if (cable_entry == "hole")
    translate([cable_x, cable_y, -1]) cylinder(d = cable_hole_d, h = wall + 2);
  else
    translate([cable_x, cable_y, -1]) cylinder(d = gland_hole_d, h = wall + 2);
}

module mount_plate()
{
  hull()
  {
    translate([W / 2 - mount_plate_w / 2, y_back - mount_plate_thk, mid_z - mount_plate_h / 2]) cube([mount_plate_w, mount_plate_thk + 0.01, mount_plate_h]);
    translate([W / 2 - mount_plate_w / 2 - mount_plate_thk, y_back - 0.01, mid_z - mount_plate_h / 2 - mount_plate_thk]) cube([mount_plate_w + 2 * mount_plate_thk, 0.02, mount_plate_h + 2 * mount_plate_thk]);
  }
}

dt_drop = 4.0;
dt_z0 = mid_z - dt_len / 2 - dt_drop;
ch_d = dt_h + dt_clear;
base_h = base_stop + dt_len + 0.5 + base_top_extra;
base_t = ch_d + base_floor;

module dovetail_profile(root, tip, h)
{
  polygon([[-root / 2, 0], [root / 2, 0], [tip / 2, h], [-tip / 2, h]]);
}

module insert_boss()
{
  along_y([W / 2, D - insert_boss_len, mid_z], insert_boss_d, insert_boss_len);
}

module back_outline2d()
{
  offset(r = corner_r) offset(delta = -corner_r) square([W, H]);
}

module back_rim()
{
  on_back(D - 0.01, rim_h + 0.01)
    intersection()
    {
      difference()
      {
        back_outline2d();
        offset(delta = -rim_w) back_outline2d();
      }
      square([W, H]);
    }
}

mount_z = min(mid_z, z_split - 1.5 - mount_pad_h / 2);

module ext_boss()
{
  on_back(D - 0.01, ext_boss_len + 0.01)
    offset(r = mount_pad_r) offset(delta = -mount_pad_r)
      translate([W / 2 - mount_pad_w / 2, mount_z - mount_pad_h / 2]) square([mount_pad_w, mount_pad_h]);
}

module insert_hole()
{
  face = deep_back ? D : D + ext_boss_len;
  along_y([W / 2, face - insert_depth, deep_back ? mid_z : mount_z], insert_hole_d, insert_depth + 1);
}

exh_z1 = H - exhaust_top_gap;
exh_z0 = exh_z1 - exhaust_rows * exhaust_h - (exhaust_rows - 1) * exhaust_row_gap;

module rear_vents()
{
  if (top_vents)
    for (i = [0 : exhaust_count - 1], r = [0 : exhaust_rows - 1])
      hull()
        for (dx = [-exhaust_w / 2 + exhaust_h / 2, exhaust_w / 2 - exhaust_h / 2])
          along_y([x_phone + 12 + exhaust_w / 2 + i * (in_len - 24 - exhaust_w) / (exhaust_count - 1) + dx, y_back - 1, exh_z0 + exhaust_h / 2 + r * (exhaust_h + exhaust_row_gap)], exhaust_h, wall + 2);
}

module brow()
{
  if (top_vents && brow_out > 0)
    hull()
    {
      translate([x_phone + 10, D - 0.01, exh_z1 + 1.5]) cube([in_len - 20, 0.01, brow_thk + brow_out * 0.4]);
      translate([x_phone + 10, D + brow_out, exh_z1 + 1.5 - brow_out * 0.4]) cube([in_len - 20, 0.01, brow_thk]);
    }
}

module tongue()
{
  difference()
  {
    translate([W / 2, D - 0.01, dt_z0]) linear_extrude(dt_len) dovetail_profile(dt_root_w, dt_tip_w, dt_h + 0.01);
    translate([W / 2 + dt_root_w / 2 - notch_depth, D - 1, dt_z0 + dt_len - notch_from_top]) cube([dt_tip_w, 2.5 + 1, notch_len]);
  }
}

module base()
{
  bump_z0 = base_stop + dt_len - notch_from_top + 0.5;
  bump_len = notch_len - 1.0;
  difference()
  {
    translate([-base_w / 2, 0, 0]) cube([base_w, base_t, base_h]);
    translate([0, -0.01, base_stop]) linear_extrude(base_h) dovetail_profile(dt_root_w + 2 * dt_clear, dt_tip_w + 2 * dt_clear, ch_d + 0.01);
    translate([arm_slot_x, -1, arm_root_z]) cube([arm_slot_w, base_t + 2, base_h]);
    translate([0, ch_d - 0.01, base_stop + dt_len / 2]) rotate([-90, 0, 0]) cylinder(d1 = m6_csk_d, d2 = m6_clear, h = (m6_csk_d - m6_clear) / 2);
    translate([0, ch_d - 1, base_stop + dt_len / 2]) rotate([-90, 0, 0]) cylinder(d = m6_clear, h = base_floor + 2);
  }
  hull()
  {
    translate([dt_root_w / 2 + dt_clear - notch_depth + 0.3, 0, bump_z0]) cube([notch_depth, 2.2, bump_len - 2]);
    translate([dt_root_w / 2 + dt_clear, 0, bump_z0]) cube([0.01, 2.2, bump_len]);
  }
  arm_in = dt_tip_w / 2 + dt_clear + 0.4;
  translate([arm_in, 0, base_h - 0.01]) cube([arm_slot_x - arm_in, base_t, 4]);
  translate([arm_in, 0, base_h + 1.0]) cube([arm_slot_x + arm_slot_w + 6 - arm_in, base_t, 3]);
}

pod_in_w = buck_wid + 2 * pod_clear;
pod_in_tall = buck_len + pod_extra_len + 2 * pod_clear;
pod_in_d = buck_hgt + 2.0;
pod_x1 = back_load ? x_phone_end + 3.5 : x_phone_end + 6.5;
pod_x0 = pod_x1 - pod_in_w;
pod_z1 = back_load ? mid_z + 16.5 : mid_z + 6.0;
pod_z0 = pod_z1 - pod_in_tall;
pod_corners = [for (x = [pod_x0 - pod_wall / 2, pod_x1 + pod_wall / 2], z = [pod_z0 - pod_wall / 2, pod_z1 + pod_wall / 2]) [x, z]];

module pod_shape2d()
{
  offset(r = pod_wall / 2) offset(delta = pod_wall / 2) translate([pod_x0, pod_z0]) square([pod_in_w, pod_in_tall]);
}

module on_back(y0, h)
{
  translate([0, y0 + h, 0]) rotate([90, 0, 0]) linear_extrude(h) children();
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
  along_y([back_load ? pod_x1 - usb_pass_d / 2 - 0.5 : x_phone_end + side_room / 2, y_back - 1, mid_z], usb_pass_d, wall + 2);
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

module pod_lid()
{
  linear_extrude(pod_lid_thk) pod_lid2d();
}

split_screw_ys = [D * 0.3, D * 0.7];
split_screw_z = split_above_window ? z_split - plug_h / 2 : z_split + lip_h / 2;

module wing_tabs()
{
  for (side = [0, 1])
    difference()
    {
      translate([side == 0 ? 0 : W - wing_tab_w, -wing_tab_t, H - wing_drop])
        hull()
        {
          cube([wing_tab_w, wing_tab_t, 0.01]);
          translate([side == 0 ? 0 : wing_tab_w - 3, 0, wing_tab_h]) cube([3, wing_tab_t, 0.01]);
          translate([side == 0 ? wing_tab_w - 3 : 3, 0, 3]) rotate([-90, 0, 0]) cylinder(r = 3, h = wing_tab_t);
        }
      wing_tab_holes(true);
    }
}

module wing_tab_holes(clear)
{
  for (side = [0, 1])
    translate([side == 0 ? wing_screw_x : W - wing_screw_x, clear ? -wing_tab_t - 1 : -0.01, H - wing_drop + 4])
      rotate([-90, 0, 0]) cylinder(d = clear ? split_screw_d : split_screw_pilot, h = clear ? wing_tab_t + 1.01 : 8);
}

module end_plugs()
{
  for (side = [0, 1])
    translate([side == 0 ? end_wall + plug_clear : W - end_wall - side_room + plug_clear, y_phone + 1.2 + plug_clear, z_split - plug_h])
      cube([side_room - 2 * plug_clear, in_thk + rear_d - 1.2 - 2 * plug_clear, plug_h + 0.01]);
}

module split_screw_holes_top()
{
  for (side = [0, 1], y = split_screw_ys)
  {
    translate([side == 0 ? -1 : W - end_wall - 0.01, y, split_screw_z]) rotate([0, 90, 0]) cylinder(d = split_screw_d, h = end_wall + 1.01);
    translate([side == 0 ? end_wall - 0.01 : W - end_wall - side_room + 1, y, split_screw_z]) rotate([0, 90, 0]) cylinder(d = split_screw_pilot, h = side_room - 1);
  }
}

module lip(c)
{
  difference()
  {
    translate([lip_inset - c, lip_inset - c, z_split - 0.01]) cube([W - 2 * (lip_inset - c), D - 2 * (lip_inset - c), lip_h + c + 0.01]);
    if (c == 0)
    {
      inner_cavity();
      window_cut();
    }
  }
}

module split_screw_holes()
{
  for (side = [0, 1], y = split_screw_ys)
  {
    translate([side == 0 ? -1 : W - lip_inset - 0.01, y, z_split + lip_h / 2]) rotate([0, 90, 0]) cylinder(d = split_screw_d, h = lip_inset + 1.01);
    translate([side == 0 ? lip_inset - 0.01 : W - end_wall + 0.2, y, z_split + lip_h / 2]) rotate([0, 90, 0]) cylinder(d = split_screw_pilot, h = end_wall - lip_inset - 0.2);
  }
}

module hood()
{
  translate([0, 0, H - cap_thk]) visor(0);
}

op_x0 = end_wall;
op_x1 = W - end_wall;
op_z0 = wall;
op_z1 = H - wall;
boss_pts = [for (x = [end_wall + side_room / 2, W - end_wall - side_room / 2], z = [op_z0 + boss_inset, op_z1 - boss_inset]) [x, z]];
mid_boss_d = 5.5;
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
      hood();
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

module lower()
{
  if (split_above_window)
    difference()
    {
      intersection()
      {
        shell();
        translate([-50, -50, -50]) cube([W + 100, D + 100, z_split + 50]);
      }
      split_screw_holes_top();
      wing_tab_holes(false);
    }
  else
    union()
    {
      intersection()
      {
        shell();
        translate([-50, -50, -50]) cube([W + 100, D + 100, z_split + 50]);
      }
      difference()
      {
        lip(0);
        split_screw_holes();
      }
    }
}

module upper()
{
  difference()
  {
    union()
    {
      intersection()
      {
        shell();
        translate([-50, -50, z_split]) cube([W + 100, D + 100, H]);
      }
      hood();
      if (split_above_window)
      {
        end_plugs();
        wing_tabs();
      }
    }
    if (split_above_window)
      split_screw_holes_top();
    else
    {
      lip(lip_clear);
      split_screw_holes();
    }
  }
}

module side_screw_pilots()
{
  for (side = [0, 1])
    translate([side == 0 ? -0.01 : W - side_screw_depth, side_screw_y, H - side_screw_z]) rotate([0, 90, 0]) cylinder(d = side_screw_pilot, h = side_screw_depth + 0.01);
}

module wing_key_grooves()
{
  for (side = [0, 1])
    translate([side == 0 ? -0.01 : W - key_w - 2 * key_clear - 0.5 + 0.5, -0.01, H - wing_drop + key_bottom - 1])
      cube([key_w + 2 * key_clear + 0.01, key_d + key_clear + 0.01, wing_drop]);
}

module cap_insert_holes()
{
  for (x = [end_wall / 2, W - end_wall / 2])
    translate([x, D / 2, H - m3_insert_depth]) cylinder(d = m3_insert_d, h = m3_insert_depth + 1);
}

module shell()
{
  difference()
  {
    union()
    {
      difference()
      {
        shell_body();
        inner_cavity();
      }
      phone_ledges();
      if (blower_on)
        blower_pocket();
      cable_well();
      if (charger_inside)
        module_tray();
      if (deep_back)
        mount_plate();
      if (quick_release)
        tongue();
      else if (deep_back)
        insert_boss();
      else
        ext_boss();
      if (cable_entry == "pod")
        pod_body();
      brow();
      back_rim();
    }
    intake_slots();
    if (blower_on)
      blower_exhaust();
    drains();
    cable_hole();
    if (cable_entry == "pod")
      pod_cuts();
    rear_vents();
    if (!quick_release)
      insert_hole();
    split_screw_holes();
  }
}

module visor(s)
{
  x0 = -s;
  x1 = W + s;
  ro = hood_r;
  ri = max(hood_r - wing_t, 0.5);
  intersection()
  {
    translate([0, 0.01, 0]) rotate([90, 0, 0]) linear_extrude(visor_len + 0.01)
      difference()
      {
        offset(r = ro) offset(delta = -ro) translate([x0, -wing_drop - ro]) square([x1 - x0, wing_drop + ro + cap_thk]);
        offset(r = ri) offset(delta = -ri) translate([x0 + wing_t, -wing_drop - ro - 1]) square([x1 - x0 - 2 * wing_t, wing_drop + ro + 1]);
      }
    translate([x0 - 1, 0, 0]) rotate([90, 0, 90]) linear_extrude(x1 - x0 + 2)
      polygon(concat([[0.02, cap_thk + 1], [-visor_len, cap_thk + 1]],
                     [for (a = [0 : 3 : 90]) [-visor_len * cos(a), -wing_drop * sin(a)]],
                     [[0.02, -wing_drop]]));
  }
}

module cap()
{
  s = wall + cap_skirt_clear;
  difference()
  {
    union()
    {
      difference()
      {
        translate([0, D + s, 0]) rotate([90, 0, 0]) linear_extrude(D + 2 * s)
          intersection()
          {
            offset(r = hood_r) offset(delta = -hood_r) translate([-s, -cap_skirt - 3 * hood_r]) square([W + 2 * s, cap_skirt + 3 * hood_r + cap_thk]);
            translate([-s - 1, -cap_skirt]) square([W + 2 * s + 2, cap_skirt + cap_thk + 1]);
          }
        translate([-cap_skirt_clear, -cap_skirt_clear, -cap_skirt - 1]) cube([W + 2 * cap_skirt_clear, D + 2 * cap_skirt_clear, cap_skirt + 1]);
      }
      visor(s);
      for (side = [0, 1])
        difference()
        {
          translate([side == 0 ? -s : W + cap_skirt_clear, -0.01, 0])
            rotate([90, 0, 90])
              linear_extrude(wall)
                polygon(concat([[-0.01, 0.01], [side_tab_y, 0.01]],
                               [for (a = [0 : 3 : 90]) [side_tab_y * cos(a), -side_tab_drop * sin(a)]],
                               [[-0.01, -side_tab_drop]]));
          translate([side == 0 ? -s - 1 : W - 1, side_screw_y, -side_screw_z]) rotate([0, 90, 0]) cylinder(d = side_screw_clear, h = s + 2);
        }
      for (side = [0, 1])
        translate([side == 0 ? -0.5 : W - key_w - key_clear + 0.0, -1, -wing_drop + key_bottom])
          cube([key_w + key_clear + 0.5 - key_clear, 1 + key_d, wing_drop - key_bottom]);
      for (x = [x_phone + 1, x_phone_end - 1 - cap_tab_len])
        translate([x, y_phone + 0.3, -(H - phone_top - 0.8)]) cube([cap_tab_len, in_thk - 0.6, H - phone_top - 0.79]);
    }
    for (x = [end_wall / 2, W - end_wall / 2])
      translate([x, D / 2, -3]) cylinder(d = m3_clear, h = cap_thk + 4);
  }
}

module trim_ghost()
{
  if (trim_mode)
    color("black")
      translate([0, flange_t + trim_leg, 0]) rotate([90, 0, 0]) linear_extrude(flange_t + 2 * trim_leg)
        difference()
        {
          offset(r = window_r + trim_depth - 1) offset(delta = -window_r) translate([win_x0, win_z0]) square([win_x1 - win_x0, win_z1 - win_z0]);
          offset(r = window_r) offset(delta = -window_r) translate([win_x0, win_z0]) square([win_x1 - win_x0, win_z1 - win_z0]);
        }
}

module phone_ghost()
{
  color("dimgray", 0.6) translate([x_phone + fit, y_phone + gasket_thk, wall + fit]) cube([phone_len, phone_thk, phone_hgt]);
}

module parts_ghost()
{
  if (charger_inside)
  {
    color("seagreen", 0.9) translate([mod_x0, pcb_y0, mod_z0]) cube([mod_len, pcb_thk, mod_wid]);
    color("seagreen", 0.5) translate([mod_x0 + 4, pcb_y0 - mod_hgt, mod_z0 + 2]) cube([mod_len - 8, mod_hgt, mod_wid - 4]);
  }
  if (blower_on)
    color("black", 0.8) translate([bl_x0 + blower_side_clear, bl_y0 + blower_clear / 2, bl_z0 + blower_side_clear]) cube([blower_size, blower_thk, blower_size]);
}

if (part == "none")
{
}
else if (part == "capclash")
  intersection()
  {
    front_body();
    back_plate();
  }
else if (part == "body_only")
  color("whitesmoke") shell();
else if (part == "clash")
  intersection()
  {
    translate([0, 0, lift]) tongue();
    translate([W / 2, D, dt_z0 - base_stop]) base();
  }
else if (part == "pod_lid")
  translate([-pod_x0, -pod_z0, 0]) pod_lid();
else if (part == "base")
  translate([0, 0, base_t]) rotate([-90, 0, 0]) base();
else if (part == "front")
  translate([0, 0, H]) rotate([180, 0, 0]) front_body();
else if (part == "back")
  translate([0, 0, -y_back]) rotate([90, 0, 0]) back_plate();
else if (part == "lower")
  rotate([90, 0, 0]) lower();
else if (part == "upper")
  translate([0, 0, H]) rotate([180, 0, 0]) upper();
else if (part == "shell")
  rotate([90, 0, 0]) lower();
else if (part == "cap")
  translate([0, 0, H]) rotate([180, 0, 0]) upper();
else if (part == "section")
  difference()
  {
    union()
    {
      color("whitesmoke") lower();
      color("lightsteelblue") upper();
      phone_ghost();
      parts_ghost();
    }
    translate([-1, -1, -1]) cube([W + 2, y_rear + 0.5, H + 2]);
  }
else
{
  translate([0, 0, lift])
  {
    if (back_load)
    {
      color("lightsteelblue") front_body();
      color("whitesmoke") translate([0, explode, 0]) back_plate();
    }
    else
    {
      color("whitesmoke") lower();
      color("lightsteelblue") translate([0, 0, explode]) upper();
    }
    phone_ghost();
    parts_ghost();
    trim_ghost();
  }
  if (cable_entry == "pod")
    translate([0, back_load ? explode : 0, lift]) color("lightsteelblue") on_back(D + pod_in_d, pod_lid_thk) pod_lid2d();
  if (quick_release)
  {
    color("dimgray") translate([W / 2, D, dt_z0 - base_stop]) base();
    color("silver") translate([W / 2, D + base_t + 3.2 + 8.5, dt_z0 + dt_len / 2]) sphere(d = 17);
  }
  else
  {

  }
}
