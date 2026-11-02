package com.carwash.constant;

/** 首頁天氣可選的縣市（座標取縣市政府所在地附近，給 Open-Meteo 查預報用） */
public enum WeatherCity {
    TAIPEI("台北市", 25.033, 121.565),
    NEW_TAIPEI("新北市", 25.012, 121.465),
    KEELUNG("基隆市", 25.128, 121.739),
    TAOYUAN("桃園市", 24.994, 121.301),
    HSINCHU_CITY("新竹市", 24.814, 120.967),
    HSINCHU_COUNTY("新竹縣", 24.839, 121.018),
    MIAOLI("苗栗縣", 24.560, 120.821),
    TAICHUNG("台中市", 24.148, 120.674),
    CHANGHUA("彰化縣", 24.052, 120.516),
    NANTOU("南投縣", 23.961, 120.972),
    YUNLIN("雲林縣", 23.709, 120.431),
    CHIAYI_CITY("嘉義市", 23.480, 120.449),
    CHIAYI_COUNTY("嘉義縣", 23.459, 120.293),
    TAINAN("台南市", 22.999, 120.227),
    KAOHSIUNG("高雄市", 22.627, 120.301),
    PINGTUNG("屏東縣", 22.552, 120.549),
    YILAN("宜蘭縣", 24.702, 121.738),
    HUALIEN("花蓮縣", 23.991, 121.611),
    TAITUNG("台東縣", 22.756, 121.144),
    PENGHU("澎湖縣", 23.571, 119.579),
    KINMEN("金門縣", 24.449, 118.377),
    LIENCHIANG("連江縣", 26.160, 119.950);

    private final String label;
    private final double latitude;
    private final double longitude;

    WeatherCity(String label, double latitude, double longitude) {
        this.label = label;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String label() {
        return label;
    }

    public double latitude() {
        return latitude;
    }

    public double longitude() {
        return longitude;
    }
}
