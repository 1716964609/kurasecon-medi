import { backendUrl, isUnauthenticated } from "@/bff/backend";
import { answerFromGuide } from "@/bff/guide-assistant";
import { askHome } from "@/bff/home";
import { refuseCrossSite, respond } from "@/bff/respond";
import { roleOf, ROLES, screenAt } from "@/guide";
import { MAX_QUESTION_LENGTH, refuseQuestion } from "@/guide/ask";
import type { ErrorCode } from "@/lib/api";

/** 一人が 10 分に聞ける数。AI の費用が増えすぎないようにする */
const MAX_QUESTIONS = 20;
const PERIOD_MS = 10 * 60 * 1000;
const asked = new Map<number, number[]>();

function isTooMany(staffId: number) {
  const now = Date.now();
  const recent = (asked.get(staffId) ?? []).filter((at) => now - at < PERIOD_MS);
  if (recent.length >= MAX_QUESTIONS) return true;
  asked.set(staffId, [...recent, now]);
  return false;
}

const refusal = (code: ErrorCode, message: string) => ({ errors: [{ message, extensions: { code } }] });

/** 手引きの「AI に聞く」。ログインした職員だけが使える。質問も答えも、保存もログにも出さない（NFR-022） */
export async function POST(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const { question, pathname, role } = await request.json();
  if (typeof question !== "string" || !question.trim() || question.length > MAX_QUESTION_LENGTH) {
    return respond(refusal("INVALID", `質問は ${MAX_QUESTION_LENGTH} 字までで書いてください`));
  }

  const context = { role: ROLES.find((one) => one === role), screenId: screenAt(String(pathname))?.id };
  if (!backendUrl()) return respond({ data: refuseQuestion(question) ?? (await answerFromGuide(question, context)) });

  const { result, session } = await askHome();
  if (isUnauthenticated(result) || !result.data) return respond({ errors: result.errors }, session);
  const { staff } = result.data.home;
  if (isTooMany(staff.id)) {
    return respond(
      refusal("CONFLICT", "続けて聞ける数を超えました。10 分ほど待つか、近くの職員に聞いてください"),
      session,
    );
  }

  const answer =
    refuseQuestion(question) ??
    (await answerFromGuide(question, { ...context, role: context.role ?? roleOf(staff.occupation) }));
  return respond({ data: answer }, session);
}
