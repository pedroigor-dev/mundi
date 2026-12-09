# Busca além do catálogo

O campo de matéria é livre. As 15 sugestões representam o catálogo de extração já especializado,
não uma lista de valores permitidos. Cada pesquisa também consulta um índice público da web.

## Busca gratuita local (padrão)

O backend usa `MUNDI_SEARXNG_URL`, com padrão `http://127.0.0.1:8088`.
O [SearXNG](https://docs.searxng.org/admin/installation-docker.html) roda no Docker local;
a configuração deste projeto usa o motor DuckDuckGo, sem conta, chave ou assinatura.
A busca é geral: não depende de cadastrar uma matéria ou um domínio de questões.

Com Docker Desktop ativo, execute `npm run dev:search`. O script gera um segredo aleatório
em `search/.env` (ignorado pelo Git) e inicia `search/compose.yaml`. O container tem imagem
fixada por digest, memória limitada a 512 MB, volume próprio e porta publicada somente em loopback.
Não compartilha cookies do navegador, não resolve CAPTCHAs e não usa rotação de proxies.
Para parar: `docker compose -f search/compose.yaml stop`.
O restart automático depende de o Docker estar rodando; após reiniciar o computador, abra o Docker Desktop.

Em Linux/macOS, gere `search/.env` com `printf 'SEARXNG_SECRET=%s\n' "$(openssl rand -hex 32)" > search/.env`
e rode `docker compose -f search/compose.yaml up -d`. Não versione esse arquivo.
Para hospedagem, configure uma instância própria acessível pelo backend, proteja a API e aplique
limites por usuário. Este Compose é para desenvolvimento local, não uma instalação pública.

SearXNG permite vários motores, mas na validação local Google respondeu acesso negado,
Brave produziu URLs inválidas e Bing retornou resultados irrelevantes. Esses motores ficaram
desativados; não houve tentativa de contornar seus bloqueios. DuckDuckGo foi o motor que
forneceu links pertinentes. Ele também pode limitar ou bloquear consultas no futuro.

O backend usa até três variantes por pesquisa, intervalo de dois segundos e cache de 30 minutos.
Resultados parciais do SearXNG geram aviso. Falhas suspendem o provedor por um minuto e ativam
Mwmbl com aviso explícito; essa alternativa não fica presa no cache por 30 minutos.
Uma chave `MUNDI_BRAVE_SEARCH_KEY` tem prioridade sobre SearXNG, quando configurada.

## Alternativa sem serviço local

Quando o buscador principal está indisponível, o backend usa a [API v2 do Mwmbl](https://api.mwmbl.org/api/v2/docs).
Não é necessário criar conta ou fornecer chave. A API recebe os termos de matéria/assunto e o IP
de saída do backend; não recebe os PDFs nem o currículo do desenvolvedor.

O [portal de desenvolvedores](https://developer.mwmbl.org/) anuncia acesso anônimo limitado
por IP. O cliente mantém intervalo mínimo de dois segundos, cache de 30 minutos/128 consultas,
no máximo três consultas por pesquisa e pausa de um minuto após erro HTTP. A disponibilidade,
a cota e a cobertura pertencem ao provedor e podem mudar.

Os resultados do índice são atribuídos ao Mwmbl na interface sob
[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
Essa licença do índice **não substitui os direitos dos autores das páginas e questões**.
Revise as [condições do provedor](https://developer.mwmbl.org/terms/) antes de uma distribuição comercial.

## Provedor opcional

Para usar uma chave que você já tenha da [Brave Search API](https://api-dashboard.search.brave.com/documentation/services/web-search),
defina `MUNDI_BRAVE_SEARCH_KEY` no ambiente do **backend** antes de iniciar `npm run dev:api`.
Com ela definida, o backend escolhe Brave; sem ela, escolhe SearXNG local. A chave não vai para o navegador,
não deve usar prefixo `NEXT_PUBLIC_` e não deve ser versionada. O script Java não lê `.env.local` do Next.js.
Nenhuma assinatura ou conta é criada pelo projeto. As variáveis devem ser definidas no ambiente do backend;
o `.env.local` do Next.js não configura o processo Java. Para desativar SearXNG, defina `MUNDI_SEARXNG_URL` vazio.

## Extração e limites

1. Gera até três consultas de exercícios, questões e listas PDF para qualquer matéria/assunto. Listas revisadas já configuradas podem usar apenas a primeira consulta.
2. Prioriza correspondência ao assunto, listas PDF e sinais de exercícios nos títulos/URLs. Visita domínios diferentes antes de repetir o mesmo domínio. Remove links óbvios de comércio, redes sociais e páginas de tags.
3. Aceita URLs HTTPS públicas, verifica DNS e robots.txt, limita tempo, tamanho e número de páginas.
4. Nos domínios conhecidos, usa o adaptador existente. Em outros, procura questões em português
   explicitamente numeradas com “Questão”/“Exercício”/“Pergunta” em títulos ou parágrafos, além de quizzes com títulos numéricos e alternativas estruturadas.
5. Sanitiza HTML, mantém imagens do mesmo domínio, fórmulas e blocos de código, e remove marcadores conhecidos de respostas.
6. Registra questões extraídas para a tradução e o PDF. Artigos, diretórios, páginas em outros idiomas,
   PDFs não reconhecidos, bloqueios e estruturas não reconhecidas permanecem como **links de consulta**.

Os resumos da API nunca viram enunciados. Links não são contados como questões nem entram no PDF.
A interface informa a origem e o estado de cada página. Títulos das páginas externas permanecem no idioma original.

Python Brasil/Dunossauro, Quiz Social e Nominato têm adaptadores específicos. Eles extraem
enunciados do próprio índice quando apropriado e de capítulos relacionados ao assunto.
Uma busca por listas não inclui capítulos de projetos ou bases de dados só por conterem a palavra
"lista". Soluções interativas e gabaritos ficam fora das questões; alternativas são normalizadas
para A), B), C) etc. A cobertura de Direito verificada ao vivo é Direito Constitucional.

Páginas de índice podem levar a uma lista HTML relacionada ou a um PDF, com profundidade máxima de um link adicional. Não se trata de um crawler ilimitado.

Há até dezesseis candidatos iniciais, oito tentativas de coleta externa e vinte questões no total.
O orçamento da descoberta é de 40 segundos, verificado entre operações; uma operação em andamento pode
acrescentar seu timeout. O catálogo complementa a busca dentro do orçamento de 65 segundos, também verificado
entre operações. O proxy aguarda até 90 segundos. Não é uma varredura exaustiva da internet.

Cada índice tem sua própria cobertura: encontrar um assunto não garante encontrar uma
questão extraível. Páginas com autenticação, CAPTCHA, JavaScript necessário, falha de rede/servidor no robots ou bloqueio
não são contornadas. Para publicar o serviço, aplique limites por usuário/IP e controle de saída de rede
no ambiente de hospedagem, além das verificações da aplicação.

`discovery-hints.json` contém pontos de partida opcionais e aliases para regressões conhecidas.
Ele complementa o índice; **não define os assuntos permitidos**. Termos fora desse arquivo seguem
o mesmo fluxo de consulta, coleta e extração genérica. Os avisos informam quando listas de referência
são usadas. As questões continuam sendo baixadas das fontes; não são conteúdo cadastrado ou inventado.
Esse mecanismo não elimina a cobertura incompleta dos buscadores; o fluxo amplo usa SearXNG,
e Mwmbl fica como alternativa de disponibilidade. Brave só entra em uso quando uma chave é configurada.

Um `robots.txt` ausente (404/410) permite seguir a coleta limitada. Respostas 401/403/429,
redirecionamentos, erros 5xx e conteúdo inválido continuam interrompendo o acesso.

## Validação

`npm run test:api` cobre respostas dos provedores, URLs malformadas, DNS privado, falhas parciais,
busca fora do catálogo, separação de links/questões, sanitização e remoção de respostas.
`npm run build` valida a interface e os contratos TypeScript.
Testes unitários usam páginas controladas: não dependem da disponibilidade da web e não consomem cota.

## Provas em PDF

Links diretos terminados em `.pdf` passam pelo coletor de PDF, que verifica HTTPS, DNS,
robots.txt, MIME, assinatura e tamanho. Quando uma página relacionada não produz questões
HTML, a descoberta tenta um link de PDF nela, dentro do orçamento de coleta. Isso não executa
JavaScript nem segue redirecionamentos. Links de gabaritos identificados são ignorados.

A busca geral analisa inicialmente duas páginas por PDF, inclusive em livros com mais
de 60 páginas. Listas de exercícios ganham prioridade no ranking em relação a livros
e apostilas genéricas. Se as duas páginas não produzirem questões, tenta uma vez as
seis primeiras, respeitando o prazo da busca. Uma janela sem questões reconhecidas gera
aviso, não conteúdo inventado. O usuário pode informar outra página inicial na importação direta.
Esse limite reduz processamento, mas o download continua limitado a 20 MB por arquivo.

O filtro pode usar o título de uma lista dedicado ao tema quando o enunciado só diz
“calcule” ou “determine”. Exige pelo menos duas palavras coincidentes e cobertura de
dois terços tanto do assunto solicitado quanto das palavras relevantes do título.
Não é um modelo semântico: listas amplas e cabeçalhos não reconhecidos ainda podem
perder questões. As regras são compartilhadas entre matérias, sem novos endereços
ou sinônimos específicos por assunto nesta correção.

A consulta explícita **Matemática / ENEM 2024** inclui o caderno azul do segundo dia do INEP
como fonte configurada, começando pela questão 136. A referência é a edição 2024, não a
edição mais recente. O texto extraído das questões serve para filtrar assuntos específicos;
a aparência é preservada como imagem. Veja `pdf-import.md` para limites e importação direta.
