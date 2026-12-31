variable "domain" {
  description = "いま持っているドメイン。この前に kurasecon-medi を付ける"
  type        = string
}

variable "github_repository" {
  description = "OIDC が名乗るリポジトリ。「所有者@所有者の番号/名前@リポジトリの番号」の形"
  type        = string

  validation {
    condition     = can(regex("^[^/@]+@[0-9]+/[^/@]+@[0-9]+$", var.github_repository))
    error_message = "所有者@番号/名前@番号 の形で書いてください。番号は gh api repos/<所有者>/<名前> で分かります。"
  }
}
