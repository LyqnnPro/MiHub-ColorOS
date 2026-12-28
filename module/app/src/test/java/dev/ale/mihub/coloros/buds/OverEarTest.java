package dev.ale.mihub.coloros.buds;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OverEarTest {
    @Test public void overEarModels() {
        for (String n : new String[]{"Soundcore Life Q30", "soundcore Life Q20+", "soundcore Life Q35", "Soundcore Q20i", "soundcore Space Q45", "soundcore Space One", "WH-1000XM5", "Sony WH-CH720N",
                "Bose QC35 II", "Bose QC45", "Bose NC 700 Headphones", "Beats Studio3", "Beats Solo Pro", "JBL TUNE770NC", "JBL LIVE 660NC", "TUNE710BT", "MOMENTUM 4", "HD 450BT",
                "MAJOR IV", "AirPods Max", "CMF Headphone Pro", "HUAWEI FreeBuds Studio", "EDIFIER W820NB"}) assertTrue(n, OverEar.is(n));
    }

    @Test public void earbudsAndUnknownNamesAreNotGuessed() {
        for (String n : new String[]{null, "", "soundcore Liberty 4 NC", "soundcore Life P3", "soundcore Space A40", "Soundcore Life A1", "WF-1000XM5", "Bose QC Earbuds II", "Beats Studio Buds +",
                "JBL TUNE230NC TWS", "JBL LIVE PRO 2 TWS", "MOMENTUM TW 4", "MOMENTUM True Wireless 3", "AirPods Pro", "Redmi Buds 6 Pro", "Monitor", "My life", "Marjorie", "Major speaker"})
            assertFalse(n, OverEar.is(n));
    }
}
