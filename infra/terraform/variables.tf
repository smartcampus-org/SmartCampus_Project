# Fournie par TF_VAR_db_password, à partir du fichier chiffré par Ansible Vault
variable "db_password" {
  description = "Mot de passe MySQL du compte smartcampus"
  type        = string
  sensitive   = true
}
