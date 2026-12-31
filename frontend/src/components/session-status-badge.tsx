import { Badge } from "@/components/ui/badge";

type SessionStatus = keyof typeof STATUS_VARIANT;

const STATUS_VARIANT = {
  受付: "outline",
  診察中: "default",
  会計待: "accent",
  会計済: "done",
} as const;

export function SessionStatusBadge({ status }: { status: SessionStatus }) {
  return (
    <Badge
      variant={STATUS_VARIANT[status]}
      className={
        status === "受付" ? "border-input text-accent-foreground" : status === "診察中" ? "font-bold" : undefined
      }
    >
      {status}
    </Badge>
  );
}
