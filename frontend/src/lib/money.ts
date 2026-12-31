export function formatNumber(value: number) {
  return value.toLocaleString("ja-JP");
}

export function formatYen(value: number) {
  return `${formatNumber(value)}円`;
}

/** 四捨五入して 10 円単位にする（BR-167） */
export function roundToTenYen(yen: number) {
  return Math.round(yen / 10) * 10;
}

/** 薬の 1 回の量を点数にする。15 円以下は 1 点、それより上は 10 円ごとに 1 点（五捨五超入） */
export function medicinePoints(yen: number) {
  return yen <= 15 ? 1 : Math.ceil(yen / 10 - 0.5);
}

/** 特別の料金の端数処理。10 円未満は 10 円に切り上げ、それ以外は四捨五入して 10 円単位にする（C-029） */
export function roundSpecialCharge(yen: number) {
  if (yen <= 0) return 0;
  return yen < 10 ? 10 : roundToTenYen(yen);
}
