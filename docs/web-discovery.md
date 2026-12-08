# Busca além do catálogo

O campo de matéria é livre. As 15 sugestões representam o catálogo de extração já especializado,
não uma lista de valores permitidos. Cada pesquisa também consulta um índice público da web.

## Sem cadastro

Por padrão, o backend usa a [API v2 do Mwmbl](https://api.mwmbl.org/api/v2/docs).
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
Com ela definida, o backend escolhe Brave; sem ela, escolhe Mwmbl. A chave não vai para o navegador,
não deve usar prefixo `NEXT_PUBLIC_` e não deve ser versionada. O script Java não lê `.env.local` do Next.js.
Nenhuma assinatura ou conta é criada pelo projeto. SearXNG ainda não é um provedor implementado.

## Extração e limites

1. Gera consultas de exercícios, questões e listas PDF para qualquer matéria/assunto. Quando faltam resultados com sinais de exercícios e correspondência ao assunto, tenta as próximas variantes.
2. Prioriza correspondência ao assunto e sinais de exercícios nos títulos/URLs. Remove links óbvios de comércio, redes sociais e páginas de tags.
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

Há até oito candidatos iniciais, quatro tentativas de coleta externa e vinte questões no total.
O orçamento da descoberta é de 40 segundos, verificado entre operações; uma operação em andamento pode
acrescentar seu timeout. O catálogo complementa a busca dentro do orçamento de 65 segundos, também verificado
entre operações. O proxy aguarda até 90 segundos. Não é uma varredura exaustiva da internet.

O índice gratuito tem cobertura irregular em português: encontrar um assunto não garante encontrar uma
questão extraível. Páginas com autenticação, CAPTCHA, JavaScript necessário, falha de rede/servidor no robots ou bloqueio
não são contornadas. Para publicar o serviço, aplique limites por usuário/IP e controle de saída de rede
no ambiente de hospedagem, além das verificações da aplicação.

`discovery-hints.json` contém pontos de partida opcionais e aliases para regressões conhecidas.
Ele complementa o índice; **não define os assuntos permitidos**. Termos fora desse arquivo seguem
o mesmo fluxo de consulta, coleta e extração genérica. Os avisos informam quando listas de referência
são usadas. As questões continuam sendo baixadas das fontes; não são conteúdo cadastrado ou inventado.
Na configuração gratuita atual, esse mecanismo não elimina a cobertura incompleta do Mwmbl.
Brave Search já está integrado, mas só entra em uso quando uma chave é configurada.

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

A consulta explícita **Matemática / ENEM 2024** inclui o caderno azul do segundo dia do INEP
como fonte configurada, começando pela questão 136. A referência é a edição 2024, não a
edição mais recente. O texto extraído das questões serve para filtrar assuntos específicos;
a aparência é preservada como imagem. Veja `pdf-import.md` para limites e importação direta.
