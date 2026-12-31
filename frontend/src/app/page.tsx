import { redirect } from "next/navigation";

// 転送だけのページなので、画面の先読みの検査から外す
export const instant = false;

export default function Home() {
  redirect("/login");
}
