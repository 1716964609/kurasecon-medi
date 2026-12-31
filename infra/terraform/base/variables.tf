variable "instance_type" {
  description = "サーバーの大きさ。メモリの割り当ては、計画の 4.2 にある"
  type        = string
  default     = "t4g.small"
}

variable "uses_spot" {
  description = "スポットインスタンスにするか。変えるとサーバーは作り直されるが、データ用のディスクと IPv6 は変わらない"
  type        = bool
  default     = false
}

variable "zone_index" {
  description = "使うアベイラビリティーゾーン。ディスクを付け替えられるように、最初に決めたら変えない"
  type        = number
  default     = 0
}

variable "data_volume_size" {
  description = "データ用のディスクの大きさ（GB）"
  type        = number
  default     = 10
}
