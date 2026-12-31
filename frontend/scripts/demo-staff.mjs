/**
 * ログイン画面の「パスワードなしで試す」に出す職員を、架空のデータの職員から作る。
 * 先に、loadDemoData で使ったパスワードを環境変数 KURASECON_DEMO_PASSWORD に入れておく。
 */
import { readFileSync, writeFileSync } from "node:fs";
import { pathToFileURL } from "node:url";

/** サーバーでは、データを置くフォルダを環境変数で渡す */
const FOLDER = process.env.KURASECON_LOCAL_DATA
  ? pathToFileURL(`${process.env.KURASECON_LOCAL_DATA}/`)
  : new URL("../../backend/local-data/", import.meta.url);
const STAFF = [
  ["医師", "doctor1"],
  ["看護師", "nurse1"],
  ["薬剤師", "pharmacist"],
  ["臨床検査技師", "laboratory"],
  ["診療放射線技師", "radiology"],
  ["理学療法士", "therapist"],
  ["管理栄養士", "dietitian"],
  ["医療事務", "clerk"],
  ["システム管理者", "admin"],
];

const password = process.env.KURASECON_DEMO_PASSWORD;
if (!password) {
  console.error("loadDemoData で使ったパスワードを、環境変数 KURASECON_DEMO_PASSWORD で渡してください");
  process.exit(1);
}
const accounts = JSON.parse(readFileSync(new URL("identity.json", FOLDER), "utf8"));
const staff = STAFF.map(([occupation, name]) => {
  const email = `${name}@minato.example`;
  return { occupation, email, otpKey: accounts.find((account) => account.email === email).otpSecret };
});
writeFileSync(new URL("demo-staff.json", FOLDER), JSON.stringify({ password, staff }, null, 2), { mode: 0o600 });
console.log(`demo-staff.json に、${staff.length} 人の職員を書きました`);
