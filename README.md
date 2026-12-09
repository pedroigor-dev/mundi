# mundi.

Java 21 · Spring Boot · Next.js · TypeScript

**Da busca à lista de exercícios, com a origem de cada questão.**

[Abrir o beta público](https://mundi-pedroigor-web.onrender.com/)

Hospedado no Render Free, sem cartão. O primeiro acesso após inatividade pode demorar
alguns minutos. Os motores de busca podem limitar o IP da hospedagem; resultados vazios
ou parciais continuam possíveis. Consulte os [limites de operação](docs/deployment.md).

O professor informa matéria e assunto. O Mundi consulta a web pelo SearXNG (DuckDuckGo local; múltiplos motores na hospedagem, sem assinatura de API), complementa com índices educacionais configurados, coleta páginas relacionadas e apresenta exercícios para revisão, remoção e download de um caderno PDF em A4, com imagens e fórmulas incorporadas. Mwmbl serve de alternativa quando o buscador local falha; A API Brave continua opcional. O botão PT-BR / EN-US traduz menus, questões e o PDF, com inferência local. O visual usa Three.js com dithering e transições que acompanham a busca real.

Remake de um projeto pessoal de 2024, inspirado na ferramenta apresentada por [Clewerton Roque](https://www.linkedin.com/feed/update/urn:li:activity:6932708849091006464/).

## Stack

| Interface | Backend | Qualidade |
| --- | --- | --- |
| Next.js · React · TypeScript · Three.js | Java 21 · Spring Boot 4.2 · jsoup · PDFBox · crawler-commons · Caffeine · OpenHTMLToPDF | JUnit · Mockito · MockMvc · Node Test · unittest |

## Fluxo

```mermaid
flowchart LR
    A[Professor: matéria e assunto] --> B[Next.js / React]
    B --> C[API Spring Boot]
    C --> W[Busca web: SearXNG / API Brave opcional]
    W -. indisponível .-> R[Mwmbl com aviso de cobertura reduzida]
    R --> E
    W --> E
    C --> D[Catálogo de fontes]
    D --> E[robots.txt e política de URLs]
    E --> F[Índice: descoberta de links relevantes]
    F --> G[Coleta HTTP limitada e cache]
    G --> H[Extração com regras versionadas]
    B --> P[Link público de prova em PDF]
    P --> G
    G --> Q[PDFBox: questões e recortes com imagens e fórmulas]
    Q --> I
    H --> I[Deduplicação e procedência]
    I --> B
    B --> N[Idioma PT-BR / EN-US]
    N --> O[Tradução local via Spring e CTranslate2]
    O --> B
    B --> J[Revisar e remover questões]
    J --> K[Exportação por IDs no Spring]
    K --> L[Incorporar imagens e fórmulas]
    L --> M[Caderno PDF A4 com referências]
```

## Rodar no Windows

Para executar os serviços em containers e preparar a publicação, consulte o
[guia de deploy do beta](docs/deployment.md). Inclui dependências, limites, healthchecks
e o que ainda precisa ser validado no endereço público.

Requisitos: Node.js 20.9+ (CI usa 24), **JDK 21** no PATH e Docker Desktop ativo para a busca ampla gratuita. O Maven Wrapper baixa o Maven; não é necessário instalá-lo. A primeira execução precisa de internet para baixar dependências.

No primeiro terminal, na raiz do projeto:

```powershell
npm ci
npm run dev:search
npm run dev:api
```

No segundo terminal:

```powershell
npm run dev
```

Para habilitar a tradução, instale Python 3.12 e execute uma vez `npm run setup:translation`. Em um terceiro terminal, mantenha `npm run dev:translation` rodando. O setup baixa aproximadamente 136 MB de modelos verificados; a tradução posterior roda localmente, sem API paga. Veja [instalação, limites e créditos da tradução](docs/translation.md).

O buscador roda em segundo plano, somente em `127.0.0.1:8088`, e volta com o Docker Desktop.
Sem Docker/SearXNG, o backend avisa e usa Mwmbl, cuja cobertura é menor. Veja [configuração da busca](docs/web-discovery.md), incluindo instalação em Linux/macOS, parada do serviço e troca de provedor. Não há garantia de resultados para toda consulta ou de extração de todo formato.

Abra `http://localhost:3000` e experimente **Ciências → sistema solar** ou **Matemática → frações**. A API inicia em `127.0.0.1:8080`; o healthcheck é `/actuator/health`. O script Windows usa o JDK encontrado no PATH para evitar conflito com um JAVA_HOME antigo.

Em macOS/Linux, configure JAVA_HOME para Java 21 e rode `./mvnw spring-boot:run` dentro de `backend`. No frontend, use os mesmos comandos npm. Para mudar o endereço da API, copie `.env.example` para `.env.local` e ajuste `MUNDI_API_URL`.

## O que funciona nesta versão

- Fontes reais de Toda Matéria, Brasil Escola, Mundo Educação, Python Brasil/Dunossauro, Quiz Social e Nominato. São 15 matérias sugeridas, incluindo Python e Direito.
- Exercícios de Python extraídos por capítulo, preservando código e excluindo soluções; questões de Direito Constitucional com alternativas da OAB e de concursos, sem gabarito no enunciado.
- Busca web para matérias e assuntos livres, além das 15 sugestões. Páginas externas com formato reconhecido viram questões; as demais aparecem como links de consulta, separados do PDF.
- Sistema solar incluído em Ciências e Geografia; o catálogo complementa a descoberta externa.
- PT-BR / EN-US para interface, questões e PDF; o original é mantido e a seleção acompanha a troca de idioma.
- Descoberta por palavras do assunto; normalização de acentos, plural simples e erros de digitação limitados. Correspondências exatas têm prioridade; aproximações recebem aviso.
- Enunciados estruturados com alternativas, ilustrações, fórmulas, URL de origem e versão do extrator.
- Remoção de gabaritos e controles conhecidos, deduplicação e limite de 20 resultados.
- Provas em PDF digital: questões objetivas em uma ou duas colunas, com recortes que preservam figuras e fórmulas. Importação por link HTTPS, filtro de assunto, questão inicial e janela de duas páginas. Livros grandes deixam de ser rejeitados apenas pela quantidade de páginas. Veja [uso e limites](docs/pdf-import.md).
- Estados de carregamento, erro, ausência de resultados e avisos de falhas parciais.
- Propostas de redação em HTML com comando e textos motivadores; mantém redações prontas como links. Veja [funcionamento e limites](docs/essay-search.md).
- Caderno PDF com cabeçalho, identificação do aluno, questões numeradas, espaço para resolução, páginas numeradas e referências.
- Imagens e fórmulas incorporadas no arquivo: o PDF pode ser aberto sem conexão. A exportação informa erro quando uma mídia identificada não pode ser preservada.
- Respeito a robots.txt, intervalo entre acessos, limites de páginas, timeout e cache limitado.

**Escopo da busca:** a descoberta não está limitada às fontes cadastradas, mas a cobertura do índice e os formatos extraíveis são limitados. Não há garantia de resultados para qualquer assunto. Não há geração de questões por IA. Veja [provedores, configuração, atribuição e limites](docs/web-discovery.md). Regras especializadas continuam em [sources.json](backend/src/main/resources/sources.json).

O professor deve revisar os enunciados antes de usar a lista. A busca não executa JavaScript remoto. PDFs digitais de provas podem ser importados por link e pela descoberta web; alterações no HTML das fontes podem exigir ajustes. Não há contas, banco persistente ou histórico salvo.

## API

```http
POST /api/v1/search
Content-Type: application/json

{"subject":"Matemática","topic":"frações"}
```

O retorno contém `items`, `warnings`, `pagesVisited`, `fetchedAt`, `webPages` (links com estado de coleta) e `searchProvider`. Cada item inclui `id`, `prompt`, `sourceUrl`, `sourceName`, `sourceTitle`, `extractorVersion`, `requiresImage`, `contentHtml` sanitizado, `mediaIssues`, `language` e `originalId`.

`GET /api/v1/subjects` lista sugestões do catálogo; a pesquisa aceita outras matérias. Campos vazios ou fora dos limites retornam 400; uma busca concorrente retorna 429. Indisponibilidade de uma fonte aparece em `warnings` e pode produzir resultados parciais ou vazios.

## Baixar o caderno PDF

1. Faça uma busca e revise os exercícios na tela.
2. Remova as questões que não deseja incluir.
3. Escolha **PT-BR** ou **EN-US** e aguarde a tradução, se aplicável.
4. Clique em **Baixar caderno PDF**. O servidor incorpora os recursos e o navegador baixa o arquivo.

O modelo usa papel A4, tipografia incorporada, verde escuro e detalhes dourados. Mantém a ordem do conteúdo e das alternativas, com ilustrações proporcionais e espaço para anotações. É um caderno de estudo, não uma prova oficial.

```http
POST /api/v1/exams/pdf
Content-Type: application/json

{"subject":"Matemática","topic":"frações","exerciseIds":["id-retornado-pela-busca"],"language":"pt-BR"}
```

A rota recebe apenas IDs de questões extraídas pelo servidor, nunca HTML ou URLs enviados pelo cliente. Retorna `application/pdf`. A interface usa o proxy `/api/exams/pdf` do Next.js.

- **400:** lista inválida, vazia, repetida ou acima de 20 questões.
- **410:** lista expirada; repita a busca. O registro é temporário, limitado a 32 MB e 30 minutos, e pode ser removido antes por pressão de cache ou reinício.
- **422:** uma imagem/fórmula identificada não pôde ser incorporada; a mensagem indica a questão. Nenhum PDF parcial é entregue.
- **429:** já existe uma exportação em andamento nesta instância.

Preserva imagens raster compatíveis com o decodificador Java (incluindo PNG/JPEG/WebP), fórmulas como imagens, sobrescritos/subscritos, MathML e SVG sanitizado. Recursos externos em SVG não são aceitos. LaTeX bruto e fórmulas que dependem de JavaScript não são convertidos automaticamente. A preservação cobre o conteúdo reconhecido pelo extrator; revise a lista e compare com a fonte quando necessário.

## Verificação

```powershell
npm run test:api
npm run build
```

Testes cobrem extração sem gabarito, questões com imagem, limites, deduplicação, links externos, falhas parciais, robots.txt, bloqueio de destinos privados e contrato HTTP. Também cobrem sanitização, MathML/SVG, imagem de fórmula inline efetivamente incorporada no PDF, dimensões A4, lista expirada e falha de mídia. Fixtures são autorais e os testes não dependem de sites externos.

A exportação foi validada ponta a ponta pelo navegador: busca de frações, download de 20 questões, conferência dos 46 recursos de imagem distintos e inspeção das 14 páginas renderizadas. Os PDFs coletados e as imagens de revisão ficam em `output/` e `tmp/`, ignorados pelo Git.

A configuração de GitHub Actions está pronta em [verify.yml.example](docs/ci/verify.yml.example). Para ativá-la, copie para `.github/workflows/verify.yml` usando uma credencial autorizada a modificar workflows. Ela executa testes Java e build frontend em cada push e pull request. A automação ainda não está ativa.

Consulte a [matriz de testes e os resultados da auditoria](docs/testing.md): 215 testes Java na versão atual; 11 testes do proxy de produção, cinco testes Python de tradução, um teste de autenticação do buscador e 55 cenários HTTP da auditoria anterior, mais buscas ampliadas e verificações de tradução descritas na matriz. O teste real opcional pode ser repetido com `python scripts/verify-live.py`. Para validar extração e PDFs de Python, listas e Direito Constitucional pelo proxy Next.js, use `python scripts/verify-python-law.py` (requer `pypdf`). As regressões de cálculo, matrizes/vetores e ABNT podem ser repetidas com `python scripts/verify-broad-topics.py`; esses casos não representam cobertura universal da web.

## Para estudar e evoluir

- [Decisões de arquitetura e limites](docs/architecture.md)
- [Como adicionar fontes e ajustar as regras](docs/sources.md)
- [Tradução local: instalação, comportamento e limites](docs/translation.md)

O backend é um monólito modular. As decisões e seus custos estão documentados para facilitar revisão, manutenção e discussão técnica.

## Créditos

- Design & Dev: [@devpedro](https://www.instagram.com/devpedro.js/).
- Modelo da mão: `generic-hand`, [WebXR Input Profiles](https://github.com/immersive-web/webxr-input-profiles), licença MIT em [hand-LICENSE.md](public/models/hand-LICENSE.md).
- Conteúdo coletado pertence às respectivas fontes. Referenciar a origem não substitui autorização de uso ou avaliação dos termos para distribuição comercial.

- Fonte Bitstream Vera incorporada nos PDFs: licença em [bitstream-vera-license.txt](backend/src/main/resources/pdf/fonts/bitstream-vera-license.txt).
