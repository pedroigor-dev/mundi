# mundi.

Java 21 · Spring Boot · Next.js · TypeScript

**Da busca à lista de exercícios, com a origem de cada questão.**

O professor informa matéria e assunto. O Mundi percorre índices educacionais configurados, coleta páginas relacionadas e apresenta exercícios para revisão, remoção e impressão em A4. O visual usa Three.js com dithering e transições que acompanham a busca real.

Remake de um projeto pessoal de 2024, inspirado na ferramenta apresentada por [Clewerton Roque](https://www.linkedin.com/feed/update/urn:li:activity:6932708849091006464/).

## Stack

| Interface | Backend | Qualidade |
| --- | --- | --- |
| Next.js · React · TypeScript · Three.js | Java 21 · Spring Boot 4.2 · jsoup · crawler-commons · Caffeine | JUnit · Mockito · MockMvc · GitHub Actions |

## Fluxo

```mermaid
flowchart LR
    A[Professor: matéria e assunto] --> B[Next.js / React]
    B --> C[API Spring Boot]
    C --> D[Catálogo de fontes]
    D --> E[robots.txt e política de URLs]
    E --> F[Índice: descoberta de links relevantes]
    F --> G[Coleta HTTP limitada e cache]
    G --> H[Extração com regras versionadas]
    H --> I[Deduplicação e procedência]
    I --> B
    B --> J[Revisar, remover e imprimir]
```

## Rodar no Windows

Requisitos: Node.js 20.9+ (CI usa 24) e **JDK 21** no PATH. O Maven Wrapper baixa o Maven; não é necessário instalá-lo. A primeira execução precisa de internet para baixar dependências.

No primeiro terminal, na raiz do projeto:

```powershell
npm ci
npm run dev:api
```

No segundo terminal:

```powershell
npm run dev
```

Abra `http://localhost:3000` e experimente **Matemática → frações**. A API inicia em `127.0.0.1:8080`; o healthcheck é `/actuator/health`. O script Windows usa o JDK encontrado no PATH para evitar conflito com um JAVA_HOME antigo.

Em macOS/Linux, configure JAVA_HOME para Java 21 e rode `./mvnw spring-boot:run` dentro de `backend`. No frontend, use os mesmos comandos npm. Para mudar o endereço da API, copie `.env.example` para `.env.local` e ajuste `MUNDI_API_URL`.

## O que funciona nesta versão

- Fontes reais do Toda Matéria, com índices de Matemática, Português, Ciências, História e Geografia.
- Descoberta de links por assunto; normalização de acentos e correspondência aproximada de termos.
- Enunciados com URL, título da página, nome da fonte, versão do extrator e aviso de imagens/fórmulas.
- Remoção de gabaritos e controles conhecidos, deduplicação e limite de 20 resultados.
- Estados de carregamento, erro, ausência de resultados e avisos de falhas parciais.
- Remoção de exercícios e impressão com referências. O navegador oferece salvar como PDF.
- Respeito a robots.txt, intervalo entre acessos, limites de páginas, timeout e cache limitado.

**Escopo da busca:** esta versão percorre fontes cadastradas, não a web inteira. Não há geração por IA, scraping de resultados do Google ou treinamento de modelo. Regras por site são configuráveis em [sources.json](backend/src/main/resources/sources.json).

Imagens e fórmulas visuais ainda precisam ser consultadas na página original. O professor deve revisar os enunciados antes de usar a lista. A busca não executa JavaScript remoto nem lê PDFs; alterações no HTML das fontes podem exigir ajustes. Não há contas, banco persistente ou histórico salvo.

## API

```http
POST /api/v1/search
Content-Type: application/json

{"subject":"Matemática","topic":"frações"}
```

O retorno contém `items`, `warnings`, `pagesVisited` e `fetchedAt`. Cada item inclui `id`, `prompt`, `sourceUrl`, `sourceName`, `sourceTitle`, `extractorVersion` e `requiresImage`.

`GET /api/v1/subjects` lista matérias configuradas. Campos vazios ou fora dos limites retornam 400; uma busca concorrente retorna 429. Indisponibilidade de uma fonte aparece em `warnings` e pode produzir resultados parciais ou vazios.

## Verificação

```powershell
npm run test:api
npm run build
```

Testes cobrem extração sem gabarito, questões com imagem, limites, deduplicação, links externos, falhas parciais, robots.txt, bloqueio de destinos privados e contrato HTTP. Fixtures são autorais e os testes não dependem de sites externos.

A configuração de GitHub Actions está pronta em [verify.yml.example](docs/ci/verify.yml.example). Para ativá-la, copie para `.github/workflows/verify.yml` usando uma credencial autorizada a modificar workflows. Ela executa testes Java e build frontend em cada push e pull request. A automação ainda não está ativa.

## Para estudar e evoluir

- [Decisões de arquitetura e limites](docs/architecture.md)
- [Como adicionar fontes e ajustar as regras](docs/sources.md)

O backend é um monólito modular. As decisões e seus custos estão documentados para facilitar revisão, manutenção e discussão técnica.

## Créditos

- Design & Dev: [@devpedro](https://www.instagram.com/devpedro.js/).
- Modelo da mão: `generic-hand`, [WebXR Input Profiles](https://github.com/immersive-web/webxr-input-profiles), licença MIT em [hand-LICENSE.md](public/models/hand-LICENSE.md).
- Conteúdo coletado pertence às respectivas fontes. Referenciar a origem não substitui autorização de uso ou avaliação dos termos para distribuição comercial.
