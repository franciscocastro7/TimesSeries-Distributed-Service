# Sistemas Distribuídos — Trabalho Prático (TimeSeries)

Implementação de um **serviço cliente/servidor distribuído** baseado em **TCP**, para registo de eventos de vendas em **séries temporais**.  
O sistema suporta múltiplos clientes concorrentes, agregações estatísticas *lazy* com cache, filtragem eficiente de eventos, notificações bloqueantes e persistência em disco com limite de séries em memória.

O objetivo do trabalho é aplicar os principais conceitos da unidade curricular de **Sistemas Distribuídos**, nomeadamente concorrência, sincronização, protocolos binários, comunicação por sockets e avaliação de desempenho.

---

## Funcionalidades Principais

- Registo e autenticação de utilizadores
- Registo de eventos de vendas (produto, quantidade, preço)
- Agregações estatísticas *on-demand* (lazy):
  - quantidade vendida
  - volume de vendas
  - preço médio
  - preço máximo
- Cache de agregações e invalidação automática
- Filtragem eficiente de eventos por conjunto de produtos
- Notificações bloqueantes:
  - vendas simultâneas
  - vendas consecutivas
- Cliente multi-threaded com **demultiplexer**
- Persistência das séries temporais em disco
- Limite máximo de **S séries em memória** (S < D)

---

## Arquitetura

O sistema segue uma arquitetura **cliente-servidor**:

- **Servidor**
  - Aceita múltiplas ligações TCP
  - Uma thread por cliente
  - Lógica de negócio centralizada (`TimeSeriesService`)
  - Sincronização com locks e conditions
  - Persistência em ficheiros (um por dia)

- **Cliente**
  - Biblioteca cliente (ClientLIB) com API e demultiplexer
  - Interface de terminal (ClientUI) para testes e demonstração
  - Suporte a múltiplas threads concorrentes por cliente

---

## Estrutura do projeto

- `src/server/` — servidor (multi-threaded)
- `src/clientLIB/` — biblioteca cliente (API + Connection com demultiplexer)
- `src/clientUI/` — interface de terminal (menu) para testes e apresentação

## Compilação e Execução

Abrir **dois ou mais terminais** (um para o servidor e um ou mais para clientes).

## Compilar

A partir da raiz do projeto:

Servidor:
```bash
find src -name "*.class" -delete
```
```bash
javac $(find src -name "*.java")
```
```bash
java -cp src server.ServerMain
```
Cliente(s):
```bash
java -cp src clientUI.ClientUI
```

---

## Avaliação do Desempenho

Para avaliar o desempenho, escalabilidade e robustez do sistema, foi desenvolvido um cliente de benchmark dedicado (`BenchMain`), que submete cargas controladas ao servidor e mede métricas quantitativas relevantes.
Métricas recolhidas
Em cada cenário são recolhidas automaticamente as seguintes métricas:
- Throughput (operações por segundo)
- Latência média (ms)
- Percentis de latência:
  - p95
  - p99
Número de operações bem-sucedidas e erros
Estas métricas permitem avaliar o comportamento do sistema sob diferentes padrões de carga e concorrência.

## Cenários de Teste

**Write-heavy**
```bash
java -cp src clientUI.BenchMain --scenario A --host 127.0.0.1 --port 12345 --clients 8 --ops 20000
```

**Cache (Cold vs Hot)**
```bash
java -cp src clientUI.BenchMain --scenario B --host 127.0.0.1 --port 12345 --clients 8 --ops 20000
```

**Carga Mista**
```bash
java -cp src clientUI.BenchMain --scenario C --host 127.0.0.1 --port 12345 --clients 8 --ops 20000
```

**Robustez**
```bash
java -cp src clientUI.BenchMain --scenario D --host 127.0.0.1 --port 12345 --clients 8 --ops 20000
```

