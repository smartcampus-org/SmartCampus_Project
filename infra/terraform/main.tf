terraform {
  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "~> 3.0"
    }
  }

  # État local. Le Jenkinsfile le range hors du workspace avec -backend-config,
  # car cleanWs() vide le workspace après chaque build.
  backend "local" {}
}

provider "docker" {}

locals {
  prefixe = "smartcampus-infra"

  # Services prêts à l'emploi : l'image officielle suffit, Ansible n'y touche pas.
  # Mêmes images que docker-compose.yml.
  images = {
    db      = "mysql:8.4"
    redis   = "redis:7.4-alpine"
    mailhog = "mailhog/mailhog:v1.0.1"
  }

  # Serveurs Ubuntu vierges, configurés ensuite par Ansible en SSH.
  # interne : port écouté dans le serveur ; http : port publié sur le poste.
  noeuds = {
    app = { ssh = 2221, http = 8083, interne = 8083 }
    web = { ssh = 2222, http = 8081, interne = 80 }
  }
}

resource "docker_network" "smartcampus" {
  name = "${local.prefixe}-net"
}

resource "docker_volume" "donnees" {
  for_each = toset(["mysql", "redis"])
  name     = "${local.prefixe}-${each.key}"
}

resource "docker_image" "service" {
  for_each     = local.images
  name         = each.value
  keep_locally = true
}

# ── Base de données ─────────────────────────────────────────
resource "docker_container" "db" {
  name    = "${local.prefixe}-db"
  image   = docker_image.service["db"].image_id
  restart = "unless-stopped"

  env = [
    "MYSQL_DATABASE=smartcampus_db",
    "MYSQL_USER=smartcampus",
    "MYSQL_PASSWORD=${var.db_password}",
    "MYSQL_RANDOM_ROOT_PASSWORD=yes",
  ]

  volumes {
    volume_name    = docker_volume.donnees["mysql"].name
    container_path = "/var/lib/mysql"
  }

  networks_advanced {
    name    = docker_network.smartcampus.name
    aliases = ["db"]
  }

  # 127.0.0.1 : ne répond qu'une fois l'initialisation terminée
  healthcheck {
    test     = ["CMD", "mysqladmin", "ping", "-h", "127.0.0.1"]
    interval = "5s"
    timeout  = "5s"
    retries  = 30
  }
  wait         = true
  wait_timeout = 180
}

# ── Redis : liste noire des JWT ─────────────────────────────
resource "docker_container" "redis" {
  name    = "${local.prefixe}-redis"
  image   = docker_image.service["redis"].image_id
  command = ["redis-server", "--appendonly", "yes"]
  restart = "unless-stopped"

  volumes {
    volume_name    = docker_volume.donnees["redis"].name
    container_path = "/data"
  }

  networks_advanced {
    name    = docker_network.smartcampus.name
    aliases = ["redis"]
  }
}

# ── MailHog : serveur SMTP de test ──────────────────────────
resource "docker_container" "mailhog" {
  name    = "${local.prefixe}-mailhog"
  image   = docker_image.service["mailhog"].image_id
  restart = "unless-stopped"

  ports {
    internal = 8025
    external = 8025
    ip       = "127.0.0.1"
  }

  networks_advanced {
    name    = docker_network.smartcampus.name
    aliases = ["mailhog"]
  }
}

# ── Serveurs app et web : Ubuntu vierge + SSH ───────────────
resource "docker_image" "noeud" {
  name = "smartcampus-noeud:1.0"
  build {
    context = "${path.module}/noeud"
  }
  triggers = {
    dockerfile = filesha1("${path.module}/noeud/Dockerfile")
    cle        = filesha1("${path.module}/noeud/cle.pub")
  }
}

resource "docker_container" "noeud" {
  for_each = local.noeuds
  name     = "${local.prefixe}-${each.key}"
  hostname = each.key
  image    = docker_image.noeud.image_id
  restart  = "unless-stopped"

  ports {
    internal = 22
    external = each.value.ssh
    ip       = "127.0.0.1"
  }
  ports {
    internal = each.value.interne
    external = each.value.http
    ip       = "127.0.0.1"
  }

  networks_advanced {
    name    = docker_network.smartcampus.name
    aliases = [each.key]
  }
}
