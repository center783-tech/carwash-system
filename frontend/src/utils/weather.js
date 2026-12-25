// WMO weather code（Open-Meteo）-> 圖示、中文說明，以及首頁天氣卡要播哪一種背景

export function describeWeather(code, isDay = true) {
  if (code === 0) return { icon: isDay ? '☀️' : '🌙', text: '晴朗' }
  if (code === 1 || code === 2) return { icon: isDay ? '🌤️' : '🌙', text: '晴時多雲' }
  if (code === 3) return { icon: '☁️', text: '陰天' }
  if (code === 45 || code === 48) return { icon: '🌫️', text: '有霧' }
  if (code >= 51 && code <= 57) return { icon: '🌦️', text: '毛毛雨' }
  if (code >= 61 && code <= 67) return { icon: '🌧️', text: '下雨' }
  if (code >= 71 && code <= 77) return { icon: '❄️', text: '降雪' }
  if (code >= 80 && code <= 82) return { icon: '🌦️', text: '陣雨' }
  if (code === 85 || code === 86) return { icon: '🌨️', text: '陣雪' }
  if (code >= 95) return { icon: '⛈️', text: '雷雨' }
  return { icon: '🌡️', text: '天氣狀況不明' }
}

/** sunny 晴、cloudy 多雲／陰／霧／雪、rain 雨、thunder 雷雨；沒有代碼時不做特效 */
export function weatherSky(code) {
  if (code == null) return null
  if (code === 0 || code === 1) return 'sunny'
  if (code >= 95) return 'thunder'
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return 'rain'
  return 'cloudy'
}

/**
 * API 有給 is_day 就照它；沒給時用當地今天的日出日落判斷，再沒有就看當地時間（6～18 點算白天）。
 * now、sunrise、sunset 都是當地時間字串 'YYYY-MM-DDTHH:mm'
 */
export function isDaytime(isDay, now, sunrise, sunset) {
  if (isDay === 0 || isDay === 1) return isDay === 1
  if (sunrise && sunset) return now >= sunrise && now < sunset
  const hour = Number(now.slice(11, 13))
  return hour >= 6 && hour < 18
}

/** 台北現在時間 'YYYY-MM-DDTHH:mm'（天氣 API 也是用 Asia/Taipei 回傳） */
export const taipeiNow = (ms = Date.now()) => new Date(ms + 8 * 3600000).toISOString().slice(0, 16)
