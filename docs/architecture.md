# Decisões técnicas

## Java 21 + Spring Boot

O backend tem uma responsabilidade concreta: descobrir páginas relevantes em índices educacionais, coletar HTML e extrair questões com procedência. Java foi escolhido para aprofundar a experiência do autor com Spring e para usar bibliotecas maduras de parsing HTML e robots.txt. NestJS também atenderia ao problema; a linguagem não determina a qualidade da solução.

## Monólito modular

Uma aplicação Spring com módulos por responsabilidade: `source`, `crawl`, `extraction`, `search`, `translation` e `pdf`. Não há demanda de equipes independentes, volume medido ou necessidade de escalonar módulos separadamente que justifique microsserviços. Frontend e backend compartilham um repositório e são processos separados.

## Busca por índices

O catálogo define índices e adaptadores especializados para 15 matérias. A matéria e seus aliases escolhem as fontes; o assunto filtra links relevantes no índice. Toda Matéria, Brasil Escola e Mundo Educação são complementados por Python Brasil/Dunossauro, Quiz Social e Nominato. Ciências consulta índices de Biologia e Geografia para incluir sistema solar. O módulo de descoberta também consulta Mwmbl ou Brave para matérias livres e páginas fora do catálogo, com extração genérica quando o formato é reconhecido. Não há travessia recursiva ilimitada nem garantia de cobertura de qualquer assunto; veja `web-discovery.md`.

## Extração configurável

Cada fonte define seletores CSS, limites de seção e versão do extrator. Ajustar regras exige inspeção do HTML e um teste com fixture autoral que reproduza sua estrutura. O conteúdo não é usado para treinar modelos. Uma versão acompanha cada resultado para ajudar a investigar mudanças no HTML da origem.

## Resiliência e acesso

- Uma busca ativa por instância; excedentes recebem HTTP 429.
- Coleta sequencial, intervalo mínimo de um segundo e respeito ao Crawl-delay até cinco segundos. Valores maiores interrompem aquela fonte.
- Timeout de seis segundos por acesso, corpo limitado a 1 MB, até três páginas de exercícios por índice e um orçamento de 40 segundos verificado entre requisições. A busca termina ao acumular 20 questões. O último acesso pode consumir até seu timeout após o orçamento.
- robots.txt é consultado antes da coleta. Arquivo ausente (404/410) permite seguir com os limites normais. Falhas de rede/servidor, redirecionamentos, conteúdo inválido e respostas 401/403/429 interrompem o acesso. Não há contorno de bloqueios ou autenticação.
- HTTPS, host exato, sem credenciais na URL, portas alternativas ou redirecionamentos. Endereços privados conhecidos são recusados por DNS.
- Cache em memória limitado a 50 páginas por dez minutos e 50 regras robots por uma hora. Não persiste ao reiniciar.
- Falha de uma página produz aviso; resultados de outras páginas continuam disponíveis.

A checagem DNS é uma defesa adicional, não substitui controle de saída de rede em produção. A resolução feita pelo cliente HTTP pode ocorrer após a validação; uma publicação deve incluir egress control, autenticação, limite por usuário e observabilidade operacional. A API está vinculada a 127.0.0.1 por padrão.

## Fronteira frontend/backend

O navegador envia matéria e assunto ao Next, que encaminha para o Spring usando `MUNDI_API_URL`. O navegador não recebe acesso a URLs arbitrárias de coleta. O Next trata a indisponibilidade da API; o React mostra carregamento, cancela a resposta local ao voltar ao início e exibe fontes, avisos e estado vazio. Cancelar no navegador não interrompe uma coleta já iniciada no servidor.

## Conteúdo e revisão

A extração produz texto e um fragmento HTML sanitizado por lista de permissões. O frontend renderiza esse fragmento; scripts, eventos, estilos arbitrários, iframes e recursos externos não autorizados são removidos. Imagens lazy-load usam o endereço original quando disponível. Gabaritos e anúncios conhecidos são removidos, mas mudanças de layout podem exigir manutenção. O professor deve revisar a lista antes de exportar.

robots.txt orienta acesso automatizado, não concede licença sobre conteúdo. As fontes são preservadas na tela e impressão; direitos de uso e termos devem ser avaliados antes de distribuição comercial. A fonte inicial sinaliza `search=yes`, `ai-input=no` e `ai-train=no`.

## Testes e CI

Os testes JUnit verificam regras de extração, separação de respostas, deduplicação, seleção de links, falhas parciais, robots.txt, bloqueio de destinos e validação HTTP. Usam fixtures autorais e mocks, sem depender da internet. O modelo de GitHub Actions em `docs/ci` executará testes e build quando ativado; a pipeline executa verificações, ela não substitui os testes. A busca real foi conferida separadamente, incluindo a interface e remoção de uma questão.

## Exportação PDF

`ExerciseRegistry` mantém os exercícios da busca em cache limitado (32 MB/30 minutos). O cliente escolhe IDs e ordem; não pode fornecer HTML ou URLs ao renderizador. A expiração retorna 410, inclusive após reinício.

`ExamAssets` incorpora imagens de hosts explicitamente cadastrados, respeitando a política HTTP e robots.txt. Impõe limites de corpo (1 MB), pixels (12 milhões), PNG normalizado (4 MB) e quantidade (80 imagens por questão). O cache de imagens é limitado a 16 MB/30 minutos. A normalização usa as dimensões antes de decodificar e mantém proporções no papel. Falha de mídia identificada interrompe o PDF com 422, em vez de eliminar uma figura necessária.

`ExamPdfRenderer` usa OpenHTMLToPDF/PDFBox com extensões MathML e SVG, fontes Bitstream Vera incorporadas e CSS paginado. O resolvedor de recursos do renderizador aceita somente imagens PNG já incorporadas: ele não acessa arquivos locais nem URLs remotas. SVGs com recursos externos não são exportados. A sanitização de MathML/SVG é compartilhada com a visualização.

Há uma exportação ativa por instância (429 para excedentes), prazo de 80 segundos para a fase de imagens e timeout de 100 segundos no proxy Next. Cancelar o download no navegador não garante interrupção do trabalho já iniciado no backend. Renderização ainda ocorre no processo Java; publicação para usuários não confiáveis deve acrescentar isolamento do trabalhador, limites por usuário e controle de memória/CPU.

O layout evita dividir questões quando cabem em uma página, mas permite quebra para questões maiores. O renderer não executa JavaScript ou TeX bruto. A preservação depende do HTML disponível e das regras do extrator, não equivale a uma captura visual universal da página.

## Correspondência de termos

A busca compara palavras normalizadas, plural simples e as variantes de primeiro/segundo grau. Evita correspondência por prefixo arbitrário. Se não houver títulos exatos no índice, admite distância de edição limitada, incluindo troca de letras vizinhas; números e palavras curtas não recebem aproximação. A interface exibe aviso. Matérias com erro de escrita só são interpretadas quando existe uma única correspondência entre as matérias cadastradas. Isso não representa busca semântica.


## Tradução local

O módulo `translation` usa um worker Python separado porque os modelos Argos/CTranslate2 têm uma implementação de referência nessa stack. Esse processo é um recurso de inferência, não uma divisão do domínio em microsserviços. A fronteira HTTP permite substituir o motor; por padrão está restrita a loopback.

O servidor resolve IDs registrados, traduz nós de texto e mantém o HTML e as mídias. O original nunca é sobrescrito. Traduções recebem IDs determinísticos separados, `language` e `originalId`; a exportação valida se o idioma das questões corresponde ao caderno. A interface mantém a seleção original para restaurar PT-BR sem retradução. Textos da interface usam um dicionário revisável, não o modelo.

A qualidade não é garantida pelo teste de integridade: conferir números, estrutura e recursos não prova equivalência semântica. O PDF e a interface indicam revisão dos termos técnicos. Limites, instalação e atribuição dos modelos estão em [translation.md](translation.md).
