import { Notice } from "@/components/notice";

/** 断られた理由、または、確かめれば続けられる注意。何もなければ出さない */
export function Refusal({ reasons, needsConfirmation }: { reasons: string[]; needsConfirmation?: boolean }) {
  if (reasons.length === 0) return null;
  return (
    <div role="alert">
      <Notice tone={needsConfirmation ? "pending" : "problem"}>
        {reasons.length === 1 ? (
          `${reasons[0]}。`
        ) : (
          <ul>
            {reasons.map((reason) => (
              <li key={reason}>{reason}</li>
            ))}
          </ul>
        )}
      </Notice>
    </div>
  );
}

/** 注意を確かめたうえで送り直すボタンの文字 */
export const CONTINUE = "確かめて続ける";
