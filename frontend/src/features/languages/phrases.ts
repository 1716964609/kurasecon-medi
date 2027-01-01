/** 患者に見せる画面の決まった文。訳を確かめた言語だけを持つ。ほかの言語には、英語を見せる */
type Phrase = { 日本語: string; 英語: string; "中国語（簡体）": string; "中国語（繁体）": string };

export const PHRASES = {
  言語: {
    日本語: "どの言語を話しますか",
    英語: "Which language do you speak?",
    "中国語（簡体）": "您说哪种语言？",
    "中国語（繁体）": "您說哪種語言？",
  },
  同意する: {
    日本語: "同意する",
    英語: "I agree",
    "中国語（簡体）": "我同意",
    "中国語（繁体）": "我同意",
  },
  同意しない: {
    日本語: "同意しない",
    英語: "I do not agree",
    "中国語（簡体）": "我不同意",
    "中国語（繁体）": "我不同意",
  },
  考えたい: {
    日本語: "考えたい",
    英語: "I want to think about it",
    "中国語（簡体）": "我想再考虑一下",
    "中国語（繁体）": "我想再考慮一下",
  },
  署名: {
    日本語: "ここに署名してください",
    英語: "Please sign here",
    "中国語（簡体）": "请在这里签名",
    "中国語（繁体）": "請在這裡簽名",
  },
  薬の確認: {
    日本語: "この薬で合っていますか",
    英語: "Is this your medicine?",
    "中国語（簡体）": "这是您在吃的药吗？",
    "中国語（繁体）": "這是您在吃的藥嗎？",
  },
  飲み方: {
    日本語: "何のために、いつ、どれだけ飲んでいますか",
    英語: "Why, when, and how much do you take?",
    "中国語（簡体）": "您为什么吃这个药？什么时候吃，每次吃多少？",
    "中国語（繁体）": "您為什麼吃這個藥？什麼時候吃，每次吃多少？",
  },
  はい: { 日本語: "はい", 英語: "Yes", "中国語（簡体）": "是", "中国語（繁体）": "是" },
  違います: { 日本語: "違います", 英語: "No", "中国語（簡体）": "不是", "中国語（繁体）": "不是" },
  費用の見込み: {
    日本語: "費用の見込み",
    英語: "Estimated cost",
    "中国語（簡体）": "预计费用",
    "中国語（繁体）": "預計費用",
  },
  含まれるもの: {
    日本語: "含まれるもの",
    英語: "What is included",
    "中国語（簡体）": "包含的项目",
    "中国語（繁体）": "包含的項目",
  },
  診察: {
    日本語: "診察",
    英語: "Doctor's consultation",
    "中国語（簡体）": "医生看诊",
    "中国語（繁体）": "醫師看診",
  },
  入院: {
    日本語: "入院",
    英語: "Hospital stay",
    "中国語（簡体）": "住院",
    "中国語（繁体）": "住院",
  },
  変わることがある: {
    日本語: "治療の内容によって、この額は変わることがあります。",
    英語: "This amount may change depending on your treatment.",
    "中国語（簡体）": "根据治疗内容，实际金额可能会有变化。",
    "中国語（繁体）": "根據治療內容，實際金額可能會有變動。",
  },
  支払い: {
    日本語: "診察や検査が終わったら、会計の窓口で支払ってください。",
    英語: "Please pay at the cashier after your visit.",
    "中国語（簡体）": "看诊和检查结束后，请到收费窗口付款。",
    "中国語（繁体）": "看診和檢查結束後，請到收費窗口付款。",
  },
  進める: {
    日本語: "進める",
    英語: "Go ahead",
    "中国語（簡体）": "继续进行",
    "中国語（繁体）": "繼續進行",
  },
  医師と相談する: {
    日本語: "医師と相談する",
    英語: "I want to talk with the doctor",
    "中国語（簡体）": "我想和医生商量",
    "中国語（繁体）": "我想和醫生商量",
  },
} satisfies Record<string, Phrase>;

export type PhraseName = keyof typeof PHRASES;

/** その言語の文と、実際に使った言語。訳がなければ英語、日本語の患者には何も添えない */
export function translate(name: PhraseName, language: string): { text: string; language: string } | null {
  if (language === "日本語") return null;
  const phrase: Record<string, string> = PHRASES[name];
  const used = phrase[language] ? language : "英語";
  return { text: phrase[used], language: used };
}
