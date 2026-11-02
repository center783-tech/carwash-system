import request from './request'

// 首頁天氣顯示的縣市（公開）-> { city, name, latitude, longitude, cities: [{ key, name }] }
export function getWeatherSetting() {
  return request.get('/settings/weather')
}

// 後台：更改首頁天氣顯示的縣市，city 為縣市代碼（例如 TAICHUNG）
export function updateWeatherSetting(city) {
  return request.put('/admin/settings/weather', { city })
}
