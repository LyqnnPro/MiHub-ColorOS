package dev.ale.mihub.coloros.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.ale.mihub.coloros.IconSpec;

/** All drawings ColorOS has for device cards, read from the My Devices app of this phone. */
@SuppressLint("DiscouragedApi")
final class Icons {
    private static final String[] SOLID = {"icon_watch", "icon_realme_watch", "icon_wristband", "device_health_icon", IconSpec.WIRELESS,
            "icon_camera", "icon_third_camera", "icon_tws_left_right", "icon_ows_left_right", "icon_hws_left_right", "icon_ohs",
            "icon_headset_neck", "icon_headset_box", "icon_box", "icon_bt_homecard", "icon_bt_a2dp_homecard", "icon_bt_handle_homecard",
            "icon_bt_flash_homecard", "icon_bt_car_homecard", "icon_phone", "icon_iphone", "icon_pad", "icon_pc", "icon_macbook", "icon_imac",
            "icon_keyboard", "icon_pencil", "icon_tv", "icon_lamp", "icon_air_conditioner", "icon_cabinet_air_conditioner",
            "icon_central_air_conditioner", "icon_smart_electric_fan", "icon_smart_wash_machine", "icon_smart_water_heater",
            "icon_electric_water_heater", "icon_car", "icon_two_wheel_car", "icon_componets_nas", "icon_e_badge", "icon_wired_power_bank",
            "icon_wireless_power_bank", "icon_separate_default"};
    private static final String[] COLORED = {"device_watch_icon", "device_smarthome_icon", "icon_camera_no_prompt", "icon_camera_prompt",
            "icon_lamp_on", "icon_tv_blue", "device_tv_icon", "icon_air_conditioner_blue", "device_phone_icon", "device_pad_icon", "device_pc_icon",
            "device_car_icon", "icon_car_coordinate", "icon_two_wheel_car_coordinate"};

    /** Drawings that belong to the button parts Google's library brings along. My Devices never shows them itself. */
    static final String[] SLOTS = {"material_ic_calendar_black_24dp", "material_ic_clear_black_24dp", "material_ic_edit_black_24dp",
            "material_ic_keyboard_arrow_left_black_24dp", "material_ic_keyboard_arrow_next_black_24dp",
            "material_ic_keyboard_arrow_previous_black_24dp", "material_ic_keyboard_arrow_right_black_24dp",
            "material_ic_menu_arrow_down_black_24dp", "mtrl_ic_arrow_drop_down", "mtrl_ic_arrow_drop_up", "mtrl_ic_cancel", "mtrl_ic_error",
            "abc_star_black_48dp", "abc_star_half_black_48dp", "abc_vector_test", "abc_ic_commit_search_api_mtrl_alpha",
            "abc_ic_go_search_api_material", "abc_ic_voice_search_api_material", "abc_ic_menu_copy_mtrl_am_alpha", "abc_ic_menu_cut_mtrl_alpha"};

    private final Resources day, night;

    Icons(Context app) {
        Resources d = null, n = null;
        try {
            Context c = app.createPackageContext(Client.MY_DEVICES, 0);
            d = mode(c, Configuration.UI_MODE_NIGHT_NO);
            n = mode(c, Configuration.UI_MODE_NIGHT_YES);
        } catch (PackageManager.NameNotFoundException ignored) {
            // No My Devices: every shelf stays empty.
        }
        day = d;
        night = n;
    }

    private static Resources mode(Context c, int mode) {
        Configuration k = new Configuration(c.getResources().getConfiguration());
        k.uiMode = (k.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | mode;
        return c.createConfigurationContext(k).getResources();
    }

    private int id(String name) {
        if (day == null) return 0;
        String[] p = name.split(":");
        return day.getIdentifier(p[p.length - 1], "drawable", p.length == 2 ? p[0] : Client.MY_DEVICES);
    }

    boolean exists(String name) { return id(name) != 0; }

    /** @param dark true for the white version that belongs on a dark button. */
    Drawable load(String name, boolean dark) {
        int id = id(name);
        if (id == 0) return null;
        try {
            Drawable d = (dark ? night : day).getDrawable(id, null);
            return d == null || d.getIntrinsicWidth() <= 0 ? null : d.mutate();
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }

    /** One of the product pictures of ColorOS. */
    Bitmap picture(String name) {
        int id = id(name);
        if (id == 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        return BitmapFactory.decodeResource(day, id, o);
    }

    List<String> solid() { return present(SOLID); }

    List<String> colored() { return present(COLORED); }

    private List<String> present(String[] names) {
        List<String> out = new ArrayList<>();
        for (String s : names) {
            IconSpec i = IconSpec.parse(s);
            if (i != null && exists(i.lit()) && exists(i.dim())) out.add(s);
        }
        return out;
    }

    /** Everything else that looks like a device icon, so icons of later ColorOS versions show up by themselves. */
    List<String> more() {
        Set<String> out = new LinkedHashSet<>(solid());
        out.addAll(colored());
        int start = id("icon_watch") & 0xFFFF0000;
        if (start == 0) return new ArrayList<>(out);
        for (int i = 0, missing = 0; i < 0x4000 && missing < 200; i++) {
            String name;
            try {
                name = day.getResourceEntryName(start | i);
                missing = 0;
            } catch (Resources.NotFoundException e) {
                missing++;
                continue;
            }
            if (!name.matches("(icon|device|system_icon)_.*") || name.matches(".*(_bg|background|arrow|close|back|more|setting|loading|selector|guide|shadow|_not_in_use|_night|_dark).*")) continue;
            Drawable d = load(name, false);
            if (d == null) continue;
            int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
            if (w < 40 || h < 40 || Math.abs(w - h) > w / 6) continue;
            String dim = name.replace("_in_use", "_not_in_use");
            out.add(!dim.equals(name) && exists(dim) ? name + "|" + dim : name);
        }
        return new ArrayList<>(out);
    }
}
