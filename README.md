# Projeto Janhes

Aplicacao Spring Boot com interface web responsiva para operacao de uma lanchonete: produtos, pedidos, caixa, gastos, relatorios em PDF, anotacoes e lembretes.

## Requisitos

- Java 17 ou superior
- PostgreSQL 17
- Windows PowerShell ou terminal equivalente

## Como executar

```powershell
.\gradlew.bat bootRun
```

Acesse:

- Sistema: http://localhost:8080
- Usuario: `admin`
- Senha: `admin12345`

O banco principal usa PostgreSQL:

- Host: `localhost`
- Porta: `5433` (PostgreSQL 17 local; padrão configurado no perfil development) ou `5432`
- Database: `janhes`
- Usuario: `postgres`
- Senha: `12345678`

A aplicacao cria e atualiza as tabelas automaticamente com Flyway.

Se o PostgreSQL informar que o banco nao existe, execute no pgAdmin ou no Query Tool conectado ao banco `postgres`:

```sql
CREATE DATABASE janhes;
```

Tambem e possivel sobrescrever a conexao sem alterar codigo:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/janhes"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="12345678"
$env:APP_ADMIN_USERNAME="admin"
$env:APP_ADMIN_PASSWORD="admin12345"
.\gradlew.bat bootRun
```

## Funcionalidades

- CRUD de produtos com nome unico, descricao, imagem, valor e status ativo.
- CRUD de pedidos com varios produtos, cliente, endereco, forma de pagamento e status.
- Total do pedido calculado automaticamente pelo back-end.
- Fechamento de caixa por periodo, separado por dinheiro, Pix e cartao.
- Relatorios financeiros por periodo com vendas, gastos e lucro/prejuizo.
- PDF automatico do relatorio financeiro.
- CRUD de gastos, anotacoes e lembretes.
- Alertas visuais para lembretes vencidos ou proximos do prazo.
- Dashboard com vendas do dia, pedidos em andamento, caixa atual, lucro do mes e alertas.
- Tela de login inicial com JWT e usuario administrativo.

## Regras financeiras

- Apenas pedidos com status `ENTREGUE` entram no caixa e nas vendas.
- Pedidos `CANCELADO` nao entram nos totais.
- Gastos registrados no periodo sao descontados no lucro.
- Relatorios respeitam as datas inicial e final selecionadas.

## Endpoints principais

- `GET /api/v1/products`
- `POST /api/v1/products`
- `GET /api/v1/orders`
- `POST /api/v1/orders`
- `GET /api/finance/dashboard`
- `GET /api/finance/cash-closing?start=2026-05-18&end=2026-05-18`
- `GET /api/finance/report?start=2026-05-01&end=2026-05-31`
- `GET /api/finance/report.pdf?start=2026-05-01&end=2026-05-31`
