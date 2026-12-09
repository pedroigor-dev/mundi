# Verificação de busca e exportação

Rodada executada em 8 de dezembro de 2026, localmente, com Java 21 e o frontend Next.js.

## Resultado

- **114 testes Java aprovados**, sem falhas ou testes ignorados.
- **55 cenários HTTP no sistema rodando aprovados**, passando pelo proxy Next e pelo backend.
- **Build de produção e checagem TypeScript aprovados.**
- Interface conferida no navegador: formulário vazio, assunto numérico, recuperação após erro, busca aproximada com aviso, busca concorrente com 429, remoção de questões, download e remoção de toda a lista.
- O PDF baixado após remover uma questão continha 14 questões, e o enunciado removido não estava no documento.
- Backend desligado: proxy retornou 503 com mensagem de indisponibilidade; serviço reiniciado após a verificação.

## Matérias e entradas reais

As contagens são uma observação desta rodada, não uma promessa de estabilidade das fontes externas.

| Matéria | Assunto | Questões |
| --- | --- | ---: |
| Matemática | Frações | 20 |
| Matemática | Equação do segundo grau / equação do 2º grau | 11 |
| Matemática | Porcentagem | 20 |
| Matemática | Geometria | 20 |
| Português | Crase | 15 |
| Português | Concordância verbal | 20 |
| Português | Verbos | 20 |
| Ciências | Células | 20 |
| Ciências | Cadeia alimentar | 20 |
| História | Revolução Francesa | 12 |
| História | Segunda Guerra Mundial | 14 |
| História | Primeira Guerra Mundial | 11 |
| Geografia | Clima | 20 |
| Geografia | Globalização | 20 |

Também foram conferidos acentos omitidos, maiúsculas, espaços excedentes, `craze`, `fracoss`, `Histora` e `Matemtica`. Resultados aproximados recebem aviso. A aproximação não altera números e prioriza correspondências exatas.

## Falhas e limites exercitados

| Área | Casos |
| --- | --- |
| Entrada | Campos vazios/nulos, só números, símbolos, emojis, palavras sem assunto, limites de 80/120 caracteres |
| Contrato HTTP | JSON quebrado, array/booleano no lugar de objeto, tipo de campo incorreto, método e Content-Type não suportados, corpo excedente |
| Busca | Matéria não cadastrada, assunto inexistente, fonte indisponível, resultados parciais, limite de páginas e de 20 questões, deduplicação |
| Concorrência | Rejeição de segunda busca e liberação após conclusão/falha |
| Coleta | robots bloqueando coleta, robots HTML/inválido, redirecionamento, HTTP 403/404/500, conteúdo não HTML e corpo truncado |
| Cache | Documento devolvido como cópia; uma extração não modifica a próxima busca |
| Conteúdo | Scripts, eventos HTML, estilos ativos, URLs locais/externas, credenciais e portas indevidas em imagens, SVG com recurso externo |
| Mídia | Endereço vazio, lazy-load vazio com imagem original válida, base64 corrompido, conteúdo não imagem, excesso de tamanho/quantidade e prazo excedido |
| PDF | Seleção vazia, repetida, nula, expirada e acima do limite; falha de imagem sem PDF parcial; recuperação após erro de renderização; ordem selecionada |
| Apresentação PDF | A4, referências, fonte incorporada, imagem de fórmula inline, MathML e SVG |

Textos parecidos com SQL e scripts foram enviados como termos de busca. Retornaram lista vazia; a aplicação não possui execução SQL nem interpretação desses termos como HTML. Isso não substitui uma auditoria de segurança.

## Correções desta rodada

1. Substituído o corte arbitrário do final de palavras por comparação de palavras, plural simples e aproximação limitada.
2. Rejeitadas buscas sem palavras antes de acessar as fontes.
3. Acrescentado o índice de Biologia à matéria Ciências, cobrindo cadeia alimentar.
4. Rejeitados HTML no limite de truncamento e robots com tipo de conteúdo incorreto.
5. Corrigida imagem com `data-src` vazio; imagens sem endereço geram aviso.
6. Avisos visíveis e mensagens diferentes para busca sem resultado e lista esvaziada pelo usuário.
7. Índice sem correspondência não gera aviso de ausência de páginas quando outro índice retornou questões; falhas reais de coleta continuam sendo informadas.

## Como repetir

Testes determinísticos, sem acesso a sites externos:

```powershell
npm run test:api
npm run build
```

Com os dois servidores em execução, teste opcional com acesso real às fontes:

```powershell
python scripts/verify-live.py
```

Requer Python 3.9+ e apenas a biblioteca padrão. Executa sequencialmente, sem teste de carga. Grava o relatório em `tmp/live-audit.json` e um PDF de amostra em `tmp/audit-sample.pdf`; ambos ficam fora do Git. O script termina com código 1 se algum contrato/resultado esperado falhar. Mudanças ou indisponibilidade nas fontes podem fazê-lo falhar e exigem investigação.

## Limites conhecidos

- Ciências → sistema solar ainda retornou zero questões compatíveis nos índices configurados. Química não é uma matéria cadastrada separadamente. Esses são casos de cobertura, não de falha HTTP.
- Busca não varre toda a internet, não percorre toda paginação dos índices e não executa JavaScript remoto. Exercícios presentes só em imagens ou com outra estrutura podem não ser reconhecidos.
- Correção ortográfica é aproximada, não um corretor universal nem interpretação semântica.
- Esta rodada não incluiu teste de carga, todas as combinações de navegador/dispositivo, toda a web ou garantia de ausência de vulnerabilidades. A CI continua dependendo de ativação do workflow documentado no README.

## Expansão de fontes — 8 de dezembro de 2026

- 116 testes Java passaram, incluindo alternativas em botões do Brasil Escola e blocos do Mundo Educação.
- Catálogo ampliado para 13 matérias e três editoras. Matérias fora do catálogo usam os índices amplos do Brasil Escola com aviso explícito.
- Consultas HTTP reais: Ciências / sistema solar (20 questões, 6 páginas); História / Segunda Guerra Mundial (20, 5); Química / ligações químicas (20, 8); Física / leis de Newton (20, 6).
- Limite de 20 questões e orçamento de 40 segundos entre requisições. Não há garantia de cobertura de qualquer assunto da internet.

## Tradução e cobertura ampliada — verificação final em 08/12/2026

- 123 testes Java e quatro testes Python passaram; build de produção Next.js passou.
- Tradução real de 20 questões de sistema solar; 19 selecionadas e exportadas pelo navegador em inglês, totalizando 10 páginas. Conferidos número de questões, texto extraído e todas as páginas renderizadas.
- Ida PT-BR → EN-US → PT-BR preservou o texto original e a remoção de uma questão. Busca direta em inglês também retornou 20 questões.
- Questão de frações com figura: HTML da imagem idêntico antes/depois da tradução; PDF em inglês com imagem incorporada, duas páginas, inspecionado visualmente.
- Casos de tradução cobertos: texto longo sem truncamento, lacunas preservadas sem repetição pelo modelo, alteração numérica rejeitada, saída HTML escapada, fórmulas/ilustrações preservadas, erro sem sobrescrever original, ID expirado e idioma incompatível com o PDF.
- Consultas adicionais reais: Literatura / romantismo (20); Filosofia / ética (15); Sociologia / cultura (15); Inglês / simple present (4); Redação / dissertação (4); Astronomia / sistema solar (20, aviso de matéria fora do catálogo).
- A integridade verificada não garante equivalência pedagógica da tradução. Vocabulário técnico e questões de idiomas precisam de revisão humana. Textos dentro das imagens permanecem no idioma original.
- Smoke test via Next.js após reiniciar o Spring: busca em inglês, 20 traduções, PDF, rejeição de idioma divergente, expiração e entradas inválidas passaram (`python scripts/verify-translation-live.py`).

## Extração de Python e Direito — 08/12/2026

- 153 testes Java passaram; build de produção Next.js passou.
- Testes novos cobrem aliases de matéria/assunto, descoberta por capítulos, prioridade de listas sobre links de projetos/dados, assunto sem correspondência, alternativas A–E, remoção de soluções e gabaritos e ausência de substituição de Direito Administrativo por Constitucional após 403.
- robots.txt 404/410 permite coleta e usa cache; 401/403/429/500 continua bloqueando. Páginas HTML inválidas e destinos privados continuam sujeitos às verificações existentes.
- Verificação HTTP real pelo proxy Next.js, incluindo exportação e comparação dos enunciados com o texto dos PDFs:

| Matéria / assunto | Questões extraídas | Páginas no PDF | Fonte |
| --- | ---: | ---: | --- |
| Programação / Python | 20 | 7 | Python Brasil / Dunossauro |
| Python / listas | 15 | 6 | Python Brasil / Dunossauro, somente capítulo de listas |
| Direito / direito constitucional | 5 | 7 | Quiz Social OAB e Nominato FGV |

Os três casos terminaram sem avisos de coleta ou mídia. PDFs incluem enunciados, alternativas quando presentes e referências. Não são apenas uma lista de links. As páginas foram renderizadas para inspeção visual. A cobertura observada depende das fontes públicas e não comprova suporte a todas as áreas do Direito ou todos os assuntos de Python.

Para repetir com frontend e backend iniciados:

```powershell
python -m pip install pypdf
python scripts/verify-python-law.py
```

O script usa páginas reais, consome cota de busca e não faz parte da CI offline. Valida respostas, fontes, enunciados no PDF, numeração, alternativas e referências. Salva os três PDFs e `python-law-verification.json` em `output/pdf/`, ignorado pelo Git. O modo de extração textual `layout` preserva a ordem visual de trechos com fontes distintas, como código inline.

## Importação de provas PDF — 08/12/2026

- 169 testes Java passaram e o build Next.js passou, incluindo a rota `/api/pdfs/import`.
- Fixtures autorais cobrem uma e duas colunas, continuação entre colunas, limites de páginas/bytes/tempo, PDF inválido ou sem texto, filtro por assunto, questão inicial e alternativas incompletas.
- A preservação de mídia é testada com figuras vetoriais, imagem abaixo da última alternativa e JPEG2000 incorporado. O decoder JBIG2 também é verificado.
- O coletor valida MIME, assinatura, robots e redirecionamentos. Uma interrupção transitória do handshake TLS permite uma repetição; falhas de confiança no certificado não são repetidas nem ignoradas.
- Mockito usa agente explícito na JVM de testes, evitando depender de autoanexação no JDK.

| Prova pública | Questões importadas | Amostra exportada | Páginas da amostra |
| --- | ---: | ---: | ---: |
| INEP ENEM 2024, segundo dia, caderno azul, a partir da 136 | 20 | 3 | 5 |
| FGV Paulínia 2021, Analista Clínico, tipo 1 | 20 | 3 | 4 |

As amostras foram renderizadas e inspecionadas. A inspeção detectou uma figura JPEG2000
ausente na questão 138 do ENEM; após adicionar o codec e a checagem prévia de imagens,
a figura foi confirmada no PDF final. Os originais e resultados não são versionados.

No navegador, o formulário importou 20 questões do ENEM e baixou um caderno de 23 páginas
com 21 imagens de recortes, questão 20 e referências. O número de recortes pode superar o
de questões quando há continuação em outra coluna. Esse teste usa o frontend e o backend reais.

Repetição das duas amostras: `python scripts/verify-pdf-import.py` com os servidores ativos
e `pypdf` instalado. Nessa rodada, a extração exigia texto selecionável e alternativas A–E; não inclui
OCR, tradução do interior dos recortes ou garantia de cobertura de todo formato de prova.

## Descoberta genérica e listas abertas — 08/12/2026

- 178 testes Java passaram. Nenhuma alteração no frontend nesta rodada.
- Consultas são geradas para qualquer matéria/assunto, sem exigir cadastro no catálogo. As variantes procuram exercícios, questões e listas PDF.
- Testes controlados verificam matéria desconhecida, resultados sem correspondência ao assunto, falha parcial do provedor e descoberta de uma lista HTML por um link da página inicial.
- Extração genérica reconhece quizzes numerados com alternativas estruturadas e listas PDF de questões abertas. Testes cobrem exclusão de respostas, alternativas incompletas e fórmulas altas que começam acima da linha do enunciado.

| Busca real | Questões extraídas | PDF da amostra |
| --- | ---: | ---: |
| Matemática / Calculo de duas variaveis | 9 | 3 páginas |
| Matemática / Matriz e vetores | 20 | 3 páginas |
| Redação / normas da ABNT | 5 | 3 páginas |
| Contabilidade / balanço patrimonial | 0 | Não gerado |
| Enfermagem / sistema cardiovascular | 0 | Não gerado |

Os três primeiros casos usam também pontos de partida públicos revisados em `discovery-hints.json`.
Eles demonstram extração real e exportação, mas **não comprovam descoberta automática de qualquer assunto**.
Os dois últimos expõem a cobertura insuficiente do índice gratuito Mwmbl. Resultados que só
coincidem com a palavra “exercícios”, sem coincidir com o assunto, agora são descartados.

Os PDFs das três amostras foram renderizados e inspecionados; a inspeção levou à correção
de um recorte que incluía o início da matriz da questão seguinte. Imagens e fórmulas são
recortes do original e precisam de revisão. Não foi executado OCR nem inventado conteúdo
para preencher buscas vazias.

Repetição: `python scripts/verify-broad-topics.py`, com os servidores ativos e `pypdf` instalado.
As amostras usam as três primeiras questões; os resultados ficam em diretórios ignorados pelo Git.
A disponibilidade das fontes externas pode mudar. Uma busca sem resultados continua sendo
possível, mesmo para assuntos aceitos pelo formulário.

## Provedor amplo gratuito — SearXNG local, 08/12/2026

O SearXNG passou a ser o provedor padrão, com DuckDuckGo habilitado na instância local.
Não houve cadastro de assuntos, adição de URLs por matéria ou alteração de `discovery-hints.json`
para esta rodada. O teste consulta a API real pelo proxy Next.js.

- 188 testes Java passaram; build de produção Next.js passou.
- Testes de provedor cobrem parsing, URLs inválidas, cache, dados parciais, queda do serviço local,
  alternativa Mwmbl com aviso, indisponibilidade de todos os provedores e restrições do endpoint.
- Descoberta faz até três consultas gerais, prioriza listas PDF e visita domínios distintos antes
  de repetir um domínio. O limite é oito tentativas externas dentro do orçamento de tempo.
- Testes de qualidade cobrem PDF com título de assunto, lista de assuntos misturados, remoção
  de soluções intercaladas e omissão de questões que dependem explicitamente de outro exercício.

| Matéria / assunto (rodada final) | Questões | Amostra exportada | Páginas do PDF |
| --- | ---: | ---: | ---: |
| Contabilidade / balanço patrimonial | 3 | 3 | 4 |
| Enfermagem / sistema cardiovascular | 11 | 3 | 3 |
| Estatística / distribuição binomial | 2 | 2 | 2 |
| Logística / gestão de estoques | 0 | — | — |
| Engenharia Elétrica / circuitos elétricos | 20 | 3 | 4 |
| Economia / oferta e demanda | 4 | 3 | 3 |

Os seis casos identificaram SearXNG como provedor. Cinco produziram questões e PDFs; Logística
encontrou fontes, mas a coleta encontrou restrições/robots indisponível e formatos não reconhecidos.
As buscas finais levaram aproximadamente 20 a 25 segundos cada nesta máquina. Quantidades podem
variar com o ranking, a disponibilidade, os limites de tempo e os formatos das páginas.

A revisão dos resultados de Estatística detectou uma solução dentro do recorte e dependência de
outras questões; as regras gerais foram corrigidas antes da rodada final. A lista de Economia
também continha exercícios de custos/receitas: o filtro foi corrigido para não liberar a lista
inteira apenas porque o cabeçalho menciona oferta e demanda.

Foram conferidos texto, fontes, incorporação de imagens e páginas renderizadas das amostras.
As imagens de circuitos e a tabela do PDF de Economia permaneceram visíveis. A inspeção foi por
amostragem, não uma revisão pedagógica de todas as questões retornadas. Recortes preservam
a resolução e tipografia do documento original, podendo ter texto pequeno.

Para repetir: `npm run dev:search`, backend/frontend ativos e `python scripts/verify-search-provider.py`
(requer `pypdf`). Relatório JSON, resultados e PDFs ficam em `output/pdf/provider-verification/`,
ignorado pelo Git. Resultados vazios são registrados; o teste falha em erro de transporte,
falha na geração de PDF, vazamento reconhecido de solução ou uso de outro provedor.
O teste não exige artificialmente que todas as buscas tenham resultados.

Essa rodada comprova uma ampliação de descoberta em áreas diferentes; não comprova cobertura
universal. Google ficou desativado após acesso negado, Brave após URLs inválidas e Bing após
resultados irrelevantes. Nenhum bloqueio foi contornado. A disponibilidade do DuckDuckGo também
pode mudar, e Mwmbl continua sendo uma alternativa de menor cobertura, indicada na interface.


## Extração de listas e janelas de PDF — 08/12/2026

- 197 testes Java passaram; build de produção Next.js passou.
- Uma prova sintética de 70 páginas verifica que a janela ignora páginas posteriores,
  preserva o número real da página e mantém IDs estáveis em janelas sobrepostas.
- Outro teste simula capa e introdução: a busca amplia a leitura de duas para até seis
  páginas quando não extrai questões, sem acessar páginas além desse limite.
- Questões que podem continuar fora da janela são omitidas. Respostas abreviadas com
  `Resp.` são cortadas; referências a subitens ausentes são rejeitadas.
- Testes de títulos usam palavras de temas diferentes, sem URLs ou exceções por matéria.
- O endpoint rejeitou `firstPage` igual a 0, -1 e 10001 com HTTP 400.
- Importação real do livro `https://docs.ufpr.br/~jrrb/CM042.pdf`: 192 páginas, leitura
  manual 1–2 aceita, zero questões nesse trecho e aviso explícito; não houve rejeição
  pelo limite antigo de 60 páginas.

Repetição da regressão real: `python scripts/verify-search-provider.py --suite pdf-window`,
com backend, frontend, SearXNG e `pypdf` disponíveis. O caso de cálculo mantém inclusive
os erros de acentuação digitados pelo usuário. O teste exige questões extraídas nesse caso,
valida a exportação e registra contagens, fontes, avisos e tempos das outras matérias.
Artefatos: `output/pdf/pdf-window-verification/` (ignorado pelo Git).

| Consulta | Questões | Amostra exportada | Páginas do PDF |
| --- | ---: | ---: | ---: |
| Matemática / Calculo de Várias Variavéis | 5 | 3 | 3 |
| Contabilidade / balanço patrimonial | 3 | 3 | 4 |
| Enfermagem / sistema cardiovascular | 14 | 3 | 3 |
| Estatística / distribuição binomial | 2 | 2 | 2 |
| Economia / oferta e demanda | 4 | 3 | 3 |

As cinco consultas finais produziram questões reais e PDFs. Cálculo passou de zero para
cinco questões na consulta relatada. Foram conferidas as três páginas da amostra de cálculo
e páginas de amostras das demais matérias; fórmulas, tabelas e referências permaneceram
visíveis. A inspeção também corrigiu o tamanho dos recortes na nova versão do extrator,
com regressão automatizada para as versões v1 e v2.

Os resultados variam com disponibilidade e ranking: Enfermagem retornou 20 questões
numa rodada e 14 na última. A leitura inicial de duas páginas sozinha havia retornado
zero em Estatística; a expansão limitada a seis recuperou duas questões. Não há
garantia de extrair qualquer PDF: bloqueios, imagens sem OCR, cabeçalhos não reconhecidos
e questões depois da janela ainda podem produzir somente links e avisos. Nenhuma URL
ou matéria foi adicionada a discovery-hints.json nesta correção.


## Propostas de redação — 08/12/2026

A consulta de Redação preserva o gênero em todas as variantes de busca. O extrator HTML
reconhece o comando e a coletânea, sem exigir questões numeradas ou retornar questões
objetivas de outra matéria. Nenhum tema ou endereço foi cadastrado para esses testes.

- 212 testes Java passaram. A primeira rodada com WebP foi interrompida por falta de
  memória nativa; a rodada final passou com `JAVA_TOOL_OPTIONS=-Xmx512m` e o backend
  temporariamente parado. O backend foi religado e os testes reais foram repetidos.
- Fixtures autorais cobrem ordem dos textos, tema separado, modelo/gabarito, referência
  a apoio ausente, imagens externas não preservadas e paginação de propostas longas.
- WebP com e sem perdas é decodificado localmente e validado por dimensões e pixels.
  MIME ausente só é aceito para assinaturas raster reconhecidas; HTML continua rejeitado.

| Tema | Propostas extraídas | PDF |
| --- | ---: | --- |
| Meio ambiente e sustentabilidade | 1 | 3 páginas; comando e quatro textos motivadores |
| Inclusão digital | 1 | 3 páginas; comando, textos e uma imagem WebP incorporada |

As três páginas de cada amostra foram renderizadas e inspecionadas. A imagem de inclusão
digital foi verificada tanto na estrutura do PDF quanto visualmente. A exportação não
contém a redação-modelo da página de meio ambiente. Outra proposta com mídia externa
não autorizada permaneceu como link, preservando a regra de não exportar uma coletânea
com imagem ausente. Propostas em PDF ainda não são extraídas por essa modalidade.

Repetição: `python scripts/verify-search-provider.py --suite essay`. Resultados e PDFs
ficam em `output/pdf/essay-verification/`, ignorado pelo Git. A disponibilidade das fontes
pode alterar resultados. Mais detalhes em [propostas de redação](essay-search.md).

## Preparação do beta em containers — 08/12/2026

- 213 testes Java passaram na rodada final, incluindo a autorização exata do endereço
  interno do SearXNG. Um ensaio anterior falhou por falta de memória nativa no notebook;
  a rodada final foi executada sem os serviços duplicados e com heap de 384 MB.
- 8 testes do proxy Next passaram: leitura limitada em bytes sem Content-Length,
  JSON inválido, 429/Retry-After, lista expirada, PDF, resposta inesperada, timeout,
  ausência de configuração de produção e remoção de parâmetros das URLs do relato.
- 4 testes Python de tradução passaram.
- As três imagens Linux/AMD64 foram construídas e os quatro serviços iniciaram com
  healthchecks saudáveis atrás do Nginx, em `127.0.0.1:3100`.
- A validação real do gateway retornou 413 para corpos de 40 KB e 3 KB na busca,
  400 para JSON inválido e 429 com Retry-After após uma rajada de solicitações.
- A interface de produção foi aberta no navegador: busca Python retornou 15 exercícios,
  lista de fontes, avisos, exportação e link para reportar problemas.

| Consulta no pacote de produção | Extraídas | Selecionadas no PDF | Páginas |
| --- | ---: | ---: | ---: |
| Matemática / Calculo de Várias Variavéis | 5 | 3 | 3 |
| Python / listas | 15 | 3 | 2 |
| Direito / direitos fundamentais | 5 | 3 | 3 |
| Redação / Meio ambiente e sustentabilidade | 1 | 1 | 3 |

Os quatro casos usaram SearXNG e geraram PDFs. As primeiras páginas foram renderizadas
e inspecionadas, incluindo as fórmulas de cálculo, recortes de Direito e textos de apoio
de Redação. Uma questão de Python foi traduzida e exportada em inglês em um PDF de duas
páginas, com a primeira conferida visualmente. Uma tentativa com outra questão foi
recusada pelo tradutor com 422/503, preservando o original; a tradução não tem garantia
de aceitação para todo texto. A consulta inglesa “Science / solar system” foi traduzida
para “Ciências / Sistema solar”.

Repetição: defina `MUNDI_TEST_URL=http://127.0.0.1:3100` e execute
`python scripts/verify-search-provider.py --suite beta`. Artefatos em
`output/pdf/beta-verification/`. Isso valida o pacote local de produção, não confirma
deploy público, disponibilidade em outro IP ou adequação a uma hospedagem de 512 MB.


## Adaptação ao Render Free (08/12/2026)

- 215 testes Java, 11 testes do proxy Node, 5 testes de tradução e 1 teste da
  autenticação WSGI passaram. TypeScript e os quatro builds Docker passaram.
- O blueprint foi validado contra o JSON Schema oficial do Render, com quatro serviços
  explicitamente gratuitos. Commit inicial de publicação: `4480fb1`.
- Os quatro containers rodaram localmente limitados a 512 MiB cada. Busca + exportação:
  cálculo: 5 questões/3 páginas; Python: 15/2; Direito: 15/3; Redação: 1/3.
  Cada PDF inclui até três questões selecionadas. Nenhum container sofreu OOM no teste.
- Leitura pontual após os testes: Java 296 MiB, Next 55 MiB, tradutor 209 MiB,
  SearXNG 84 MiB. Essas medidas não são máximos nem previsão sob carga concorrente.
- Healthchecks públicos responderam; API, tradutor e buscador retornaram 401 sem a
  chave. O buscador autenticado retornou dez resultados reais. A tradução de consulta
  `Science / solar system` retornou `Ciências / Sistema solar`.
- A validação encontrou e corrigiu um problema no aquecimento: o Actuator usa o media
  type `application/vnd.spring-boot.actuator.v3+json`. Agora é validado o JSON com
  `status=UP`, sem exigir apenas `application/json`; há teste de regressão.
- Estes resultados são locais. Os resultados do endereço público são registrados
  separadamente após a conclusão do deploy.


### Resultado público no Render

Endereço: https://mundi-pedroigor-web.onrender.com/ (08/12/2026).
Todos os quatro serviços publicados no plano Free, sem cartão. Healthchecks 200;
endpoints internos sem chave 401. Interface aberta no navegador e menus PT-BR/EN-US
conferidos. API/buscador em `a0ce2ff`, interface/tradutor em `4480fb1`.

| Caso | Questões | PDF | Resultado |
| --- | ---: | --- | --- |
| Python / listas | 15 | 3 selecionadas, 2 páginas | Passou |
| Direito / direitos fundamentais | 15 | 3 selecionadas, 3 páginas | Passou |
| Redação / Meio ambiente e sustentabilidade | 1 | 3 páginas | Passou |
| Cálculo / Calculo de Várias Variavéis | 0 | Não gerado | Falhou |
| Python / temperaturas mensais, tradução EN | 1 | 2 páginas | Passou |

Cálculo teve 503 durante uma atualização e, repetido depois, retornou zero com fallback
Mwmbl. Logs confirmaram CAPTCHA no DuckDuckGo e 429 no Brave; nenhum foi contornado.
Bing, Brave e DuckDuckGo foram mantidos como motores alternativos, com aviso quando um
falha. A importação direta do PDF de cálculo do IFSC também retornou 422 na hospedagem.
A execução local com 512 MiB passou nesse assunto; isso não garante acesso a partir do
IP público. **A suíte pública não passou integralmente.**

As primeiras páginas de PDFs públicos de Direito, redação e Python traduzido foram
renderizadas e inspecionadas. A tradução de consulta `Science / solar system` retornou
`Ciências / Sistema solar`. Traduções podem ser recusadas quando mudam quantidades;
recortes de PDFs continuam no idioma original. Não houve publicação de resultados
inventados para substituir falhas de coleta.

Para repetir apenas um caso sem refazer toda a suíte:
`python scripts/verify-search-provider.py --suite beta --case calculo`.
`MUNDI_TEST_TIMEOUT` permite configurar a espera por inicialização gratuita (padrão 330s).
