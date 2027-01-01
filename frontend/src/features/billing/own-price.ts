type Charge = { yenPerPoint: string; accident: object | null };

/** 日本の公的な保険を使わない分は、自院の単価で計算する（BR-479）。事故の分は、払う人と一緒に別に示す */
export const ownPrice = ({ yenPerPoint, accident }: Charge) =>
  accident === null && Number(yenPerPoint) !== 10 ? `1 点 ${Number(yenPerPoint)} 円` : undefined;
