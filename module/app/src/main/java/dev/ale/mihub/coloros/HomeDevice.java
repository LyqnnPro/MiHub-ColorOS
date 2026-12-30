package dev.ale.mihub.coloros;

/** A device known to Xiaomi Home. online is null when neither Xiaomi's server nor the saved copy knows. */
record HomeDevice(String did, String model, String name, String room, String picture, Boolean online, Kind kind) {

    HomeDevice {
        name = name == null || name.isBlank() ? model : name.trim();
        room = room == null ? "" : room.trim();
        picture = picture != null && picture.startsWith("https://") ? picture : null;
    }

    /** Null for entries that are not real devices. */
    static HomeDevice of(String did, String model, String name, String room, String picture, Boolean online) {
        Kind kind = Kind.ofModel(model);
        return kind == null || did == null || did.isEmpty() ? null
                : new HomeDevice(did, model, name, room, picture, online, kind);
    }

    HomeDevice withOnline(Boolean state) { return new HomeDevice(did, model, name, room, picture, state, kind); }

    HomeDevice withPicture(String link) { return new HomeDevice(did, model, name, room, link, online, kind); }

    boolean fromWifi() { return WifiRouters.is(did); }

    /** Never contains Xiaomi's own device number, because My Devices may pass entry ids on. */
    String cardId() { return OwnRows.idOf("xiaomi-home:" + did); }
}
