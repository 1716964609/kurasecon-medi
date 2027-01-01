import { backendUrl, callAsStaff, isUnauthenticated } from "@/bff/backend";
import { answerFromGuide } from "@/bff/guide-assistant";
import { askHome } from "@/bff/home";
import { refuseCrossSite, respond } from "@/bff/respond";
import { graphql } from "@/gql";
import type { StartGuideAiMutation } from "@/gql/graphql";
import { roleOf, ROLES, screenAt } from "@/guide";
import { MAX_QUESTION_LENGTH, refuseQuestion } from "@/guide/ask";
import type { ErrorCode } from "@/lib/api";

const START_AI = graphql(`
  mutation StartGuideAi {
    startGuideAi
  }
`);

/** AI の回数を 1 回使う。使い切っているときと、数えられないときは false */
async function startAi() {
  const { result } = await callAsStaff<StartGuideAiMutation>({ query: START_AI.toString() });
  return result.data?.startGuideAi === true;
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
  if (!backendUrl())
    return respond({ data: refuseQuestion(question) ?? (await answerFromGuide(question, context, async () => true)) });

  const { result, session } = await askHome();
  if (isUnauthenticated(result) || !result.data) return respond({ errors: result.errors }, session);
  const { staff } = result.data.home;

  const answer =
    refuseQuestion(question) ??
    (await answerFromGuide(question, { ...context, role: context.role ?? roleOf(staff.occupation) }, startAi));
  return respond({ data: answer }, session);
}
