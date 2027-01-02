import { useEffect, useEffectEvent, useState } from "react";
import { graphql } from "@/gql";
import { useSavePatientFile } from "@/features/files/patient-files";
import { ApiError, execute } from "@/lib/api";
import { useBeforeLogout } from "@/lib/before-logout";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { composeRecord, parseRecord } from "@/features/records/record-content";

graphql(`
  fragment RecordDocument on ClinicalDocument {
    id
    content
    status
    patientId
    authorId
    performedAt
    sessionId
  }
`);

const RECORD = graphql(`
  query OutpatientRecord($sessionId: Long!) {
    outpatientRecord(sessionId: $sessionId) {
      session {
        id
        status
        patientId
        doctorId
        scheduledAt
        patientMemo
        visitPurposeId
      }
      record {
        ...RecordDocument
      }
      pastRecords {
        ...RecordDocument
      }
      editorName
      isEditable
      aiConfirmedBy
    }
  }
`);

/** 職員が代わりに入力し、医師の確認を待っているもの */
const CONFIRMATIONS = graphql(`
  query OpenConfirmations {
    confirmationRequests {
      id
      patientId
      clinicalDocumentId
      patientDiseaseId
      requestedBy
    }
  }
`);

const OPEN = graphql(`
  mutation OpenOutpatientRecord($sessionId: Long!) {
    openOutpatientRecord(sessionId: $sessionId) {
      isEditable
    }
  }
`);

const CLOSE = graphql(`
  mutation CloseOutpatientRecord($sessionId: Long!) {
    closeOutpatientRecord(sessionId: $sessionId)
  }
`);

const KEEP_OPEN = graphql(`
  mutation KeepOutpatientRecordOpen($sessionId: Long!) {
    keepOutpatientRecordOpen(sessionId: $sessionId)
  }
`);

const SAVE = graphql(`
  mutation SaveOutpatientRecord($sessionId: Long!, $input: RecordInput!) {
    saveOutpatientRecord(sessionId: $sessionId, input: $input) {
      id
    }
  }
`);

/** 入力が止まってから、下書きを保存するまでの時間 */
const AUTOSAVE_MILLISECONDS = 2000;
/** 開いていることを知らせる間隔。2 分知らせないと、ロックは外れる（BR-057） */
const KEEP_OPEN_MILLISECONDS = 30_000;

let last: Promise<unknown> = Promise.resolve();

/** 開く、保存する、閉じるの順番が入れ替わらないように、前の操作が終わるのを待つ */
function inTurn<Result>(action: () => Promise<Result>): Promise<Result> {
  const next = last.then(action);
  last = next.catch(() => undefined);
  return next;
}

export const useRecordQuery = (sessionId: number) => useData(RECORD, { sessionId }, { pollSeconds: 15 });

export const useOpenConfirmations = (patientId: number) =>
  (useData(CONFIRMATIONS, {}).data?.confirmationRequests ?? []).filter((request) => request.patientId === patientId);

type RecordView = NonNullable<ReturnType<typeof useRecordQuery>["data"]>["outpatientRecord"];

/** 今日の診療録の編集。開いている間だけ編集ロックを持つ（BR-057） */
export function useRecordEditor({ session, record, editorName, isEditable }: RecordView) {
  const act = useAction();
  const saveFile = useSavePatientFile();
  const isDoctor = useMe()?.staff.role === "医師";
  // 医師が開くと、すぐに診察を始める。職員と、送信した後は、編集を選んでから始める
  const [isRequested, setIsRequested] = useState(false);
  const isAutomatic = isDoctor && (session.status === "受付" || session.status === "診察中");
  const wantsLock = isAutomatic || isRequested;
  const isLockedByOther = editorName !== null && !isEditable;

  /** 打ち込んだ文章。空なら、保存した内容と同じ */
  const [draft, setDraft] = useState<string | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const { text: savedText, fileIds } = parseRecord(record?.content ?? "");
  const sessionId = session.id;

  useEffect(() => {
    if (!wantsLock || isLockedByOther) return;
    inTurn(() => act(OPEN, { sessionId })).catch(report);
    return () => {
      // 送信した後などは、もうロックがないので断られる。それでよい
      inTurn(() => act(CLOSE, { sessionId }, [RECORD])).catch(() => undefined);
    };
  }, [act, sessionId, wantsLock, isLockedByOther]);

  // 停電やブラウザの停止でロックが残らないように、開いている間だけ延ばす
  useEffect(() => {
    if (!isEditable) return;
    const keep = async () => {
      const { keepOutpatientRecordOpen: isMine } = await execute(KEEP_OPEN, { sessionId });
      // しばらく止まっていて外れたときは、取り直す。ほかの人が取っていれば、その人の名前が出る
      if (!isMine) await act(OPEN, { sessionId }, [RECORD]);
    };
    const timer = setInterval(() => inTurn(keep).catch(() => undefined), KEEP_OPEN_MILLISECONDS);
    return () => clearInterval(timer);
  }, [act, sessionId, isEditable]);

  // ログアウトした後では断られるので、先に保存してロックを外す
  useBeforeLogout(async () => {
    if (!isEditable) return;
    await flush();
    await inTurn(() => execute(CLOSE, { sessionId }));
  });

  function report(cause: unknown) {
    if (!(cause instanceof ApiError)) throw cause;
    setError(cause);
  }

  function save(text: string, files: number[]) {
    const input = { content: composeRecord(text, files) };
    return inTurn(() => act(SAVE, { sessionId, input }, [RECORD, CONFIRMATIONS]));
  }

  /** 書きかけの文章を保存する。ほかの操作で本文が変わる前にも呼ぶ */
  async function flush() {
    if (draft === null) return;
    setError(null);
    // 保存している間に打った分は、書きかけのまま残す
    if (draft !== savedText && (draft.trim() || record)) await save(draft, fileIds);
    setDraft((current) => (current === draft ? null : current));
  }

  const autosave = useEffectEvent(() => {
    if (isEditable) flush().catch(report);
  });
  useEffect(() => {
    if (draft === null) return;
    const timer = setTimeout(autosave, AUTOSAVE_MILLISECONDS);
    return () => clearTimeout(timer);
  }, [draft]);

  // タブを閉じるときも、書きかけの文章を失わない。保存と同時には閉じられないので、そのときのロックは 2 分で外れるのを待つ
  const leave = useEffectEvent(() => {
    if (!isEditable) return;
    if (draft === null) execute(CLOSE, { sessionId }, { keepalive: true }).catch(() => undefined);
    else {
      const input = { content: composeRecord(draft, fileIds) };
      execute(SAVE, { sessionId, input }, { keepalive: true }).catch(() => undefined);
    }
  });
  useEffect(() => {
    window.addEventListener("pagehide", leave);
    return () => window.removeEventListener("pagehide", leave);
  }, []);

  /** 図と写真を、患者のファイルとして保存し、本文に入れる */
  async function addImages(images: { file: File; title: string }[]) {
    const added: number[] = [];
    for (const { file, title } of images) {
      added.push(await saveFile(session.patientId, file, { title }));
    }
    await save(draft ?? savedText, [...fileIds, ...added]);
  }

  return {
    /** 編集ロックを待っているところ */
    isOpening: wantsLock && !isEditable && !isLockedByOther && !error,
    text: draft ?? savedText,
    fileIds,
    isDoctor,
    /** 保存していない文章があるか */
    isUnsaved: draft !== null && draft !== savedText,
    canEdit: isEditable,
    isLockedByOther,
    error,
    write: setDraft,
    flush,
    saveNow: () => flush().catch(report),
    addImages,
    removeImage: (id: number) =>
      save(
        draft ?? savedText,
        fileIds.filter((fileId) => fileId !== id),
      ),
    start: () => setIsRequested(true),
    stop: () => flush().then(() => setIsRequested(false), report),
  };
}
