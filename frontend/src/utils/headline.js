// Hero 標題的輪替詞：字數相同，換字時寬度才不會變
export const HEADLINE_WORDS = ['重新發亮', '煥然一新', '乾淨清爽']

// 捲過這些距離（px）就換下一個詞；都在標題還看得到的範圍內
const STEPS = [60, 170]

export const headlineIndex = (scrollY) => STEPS.filter((y) => scrollY >= y).length
