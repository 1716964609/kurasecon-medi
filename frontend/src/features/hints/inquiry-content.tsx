import { withoutRuleNumbers } from "@/lib/api";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { questionOf, type InquiryView } from "./inquiry";

/** 医事課からの質問と、医師の返事 */
export function InquiryContent({ view }: { view: InquiryView }) {
  const { inquiry, requestedByName, doctorName, repliedByName, source } = view;
  return (
    <>
      <div className="rounded-lg bg-background px-3.5 py-2.5">
        <p className="text-xs text-muted-foreground">{formatShortDate(inquiry.serviceDate)} の診療</p>
        <p className="font-bold">{withoutRuleNumbers(inquiry.subject)}</p>
        <p className="mt-1 whitespace-pre-wrap">{questionOf(inquiry)}</p>
        {source && <p className="mt-1 text-xs text-muted-foreground">根拠　{source}</p>}
      </div>
      <p className="px-1 text-xs text-muted-foreground">
        {requestedByName} さんから {doctorName} へ　{formatDateTime(toLocal(inquiry.requestedAt))}
      </p>
      {inquiry.answer && (
        <div className="rounded-lg bg-info-soft px-3.5 py-2.5 text-info">
          <p className="font-bold">{inquiry.answer}</p>
          {inquiry.reply && <p className="whitespace-pre-wrap">{inquiry.reply}</p>}
          <p className="mt-1 text-xs">
            {repliedByName}　{inquiry.repliedAt && formatDateTime(toLocal(inquiry.repliedAt))}
          </p>
        </div>
      )}
    </>
  );
}
