import { nextId, useFakeStore } from "@/fake/store";
import type { ClinicalDocument, Disease } from "@/fake/types";
import { useOrders } from "@/fake/screens/orders/use-orders";

/** 外来診療録と傷病名の、代行入力と承認（UC-027 の A4、UC-029 の A3、UC-046 の A1）。S04 と S17 で使う */
export function useDocuments() {
  const { data, update } = useFakeStore();
  const isDoctor = useOrders().isDoctor(data.currentStaff);

  /** 医師でない人が書いたら「未承認」にして、書く前の内容を残す */
  function write(sessionId: string, change: (current: ClinicalDocument) => Partial<ClinicalDocument>) {
    update((d) => {
      const current = d.documents.find((doc) => doc.sessionId === sessionId) ?? { sessionId, content: "" };
      const proxy = isDoctor
        ? {}
        : {
            proxyBy: d.currentStaff,
            approved: current.approved ?? { content: current.content, images: current.images },
          };
      return {
        documents: [
          ...d.documents.filter((doc) => doc.sessionId !== sessionId),
          { ...current, ...change(current), ...proxy },
        ],
      };
    });
  }

  function addText(sessionId: string, text: string) {
    write(sessionId, ({ content }) => ({ content: content ? `${content}\n${text}` : text }));
  }

  function addImages(sessionId: string, added: { title: string; url: string }[]) {
    write(sessionId, ({ images = [] }) => ({
      images: [...images, ...added.map((image, index) => ({ ...image, id: String(Number(nextId(images)) + index) }))],
    }));
  }

  function settle(sessionIds: string[], isApproved: boolean) {
    update((d) => ({
      documents: d.documents.map((doc) =>
        sessionIds.includes(doc.sessionId)
          ? { ...doc, ...(!isApproved && doc.approved), proxyBy: undefined, approved: undefined }
          : doc,
      ),
    }));
  }

  function addDiseases(diseases: Omit<Disease, "id">[]) {
    update((d) => ({
      diseases: [
        ...d.diseases,
        ...diseases.map((disease, index) => ({
          ...disease,
          id: String(Number(nextId(d.diseases)) + index),
          proxyBy: isDoctor ? undefined : d.currentStaff,
        })),
      ],
    }));
  }

  function settleDiseases(ids: string[], isApproved: boolean) {
    update((d) => ({
      diseases: isApproved
        ? d.diseases.map((disease) => (ids.includes(disease.id) ? { ...disease, proxyBy: undefined } : disease))
        : d.diseases.filter((disease) => !ids.includes(disease.id)),
    }));
  }

  return { isDoctor, write, addText, addImages, settle, addDiseases, settleDiseases };
}
