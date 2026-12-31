/** 末尾の桁が検証番号と合うか（BR-039）。右から 2 と 1 を交互に掛け、各位の数を足す */
function hasValidCheckDigit(number: string) {
  const digits = [...number].map(Number);
  const check = digits.pop();
  const sum = digits
    .reverse()
    .map((digit, index) => digit * (index % 2 === 0 ? 2 : 1))
    .reduce((total, value) => total + Math.floor(value / 10) + (value % 10), 0);
  return (10 - (sum % 10)) % 10 === check;
}

/** 保存はできるが、確かめてほしいこと（UC-019 の A4、UC-020 の A5） */
export function numberWarnings(label: string, value: string | undefined, lengths: number[]) {
  if (!value) return [];
  if (!/^\d+$/.test(value) || !lengths.includes(value.length))
    return [`${label}は ${lengths.join(" 桁か ")} 桁の数字です。`];
  return hasValidCheckDigit(value) ? [] : [`${label}の検証番号が合いません。`];
}
