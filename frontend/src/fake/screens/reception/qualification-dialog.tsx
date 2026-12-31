import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { cn } from "@/lib/utils";
import type { Patient, Session } from "@/fake/types";
import { formatTime } from "@/lib/format";
import { compareInsurance } from "./compare-insurance";

/** D03 資格確認の結果（UC-017 の手順 3～5） */
export function QualificationDialog({
  open,
  onOpenChange,
  session,
  patient,
  onApply,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  session: Session;
  patient: Patient;
  onApply: () => void;
}) {
  const { qualification } = session;
  if (qualification.state !== "変更あり") return null;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>資格確認の結果</DialogTitle>
          <DialogDescription>
            {patient.name}　{patient.patientNumber}　{formatTime(qualification.checkedAt)} に確認
          </DialogDescription>
        </DialogHeader>
        <Table>
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead>項目</TableHead>
              <TableHead>登録している内容</TableHead>
              <TableHead>照会した内容</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {compareInsurance(patient.insurance, qualification.checked).map((item) => (
              <TableRow key={item.label} className={cn(item.differs && "bg-problem-soft hover:bg-problem-soft")}>
                <TableCell>{item.label}</TableCell>
                <TableCell>{item.registered}</TableCell>
                <TableCell className={cn(item.differs && "font-bold text-problem")}>{item.checked}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        <p className="text-muted-foreground">
          更新すると、今の保険は新しい保険の開始日の前日で終わり、照会した内容が登録されます。
        </p>
        <DialogFooter>
          <DialogClose render={<Button variant="secondary" />}>更新しない</DialogClose>
          <Button onClick={onApply}>照会した内容で更新する</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
