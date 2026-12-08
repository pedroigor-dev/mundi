# Como adicionar ou ajustar uma fonte

Edite `backend/src/main/resources/sources.json` e reinicie o backend. Para manter configurações fora do repositório, use `MUNDI_SOURCES=file:C:/caminho/sources.json` (no Linux, `file:/caminho/sources.json`).

| Campo | Finalidade |
| --- | --- |
| `name` | Nome público mostrado junto à questão |
| `host` | Host exato permitido, sem protocolo |
| `mediaHosts` | Hosts exatos de imagens/CDN permitidos além do host da fonte |
| `indexUrl` | Índice HTTPS que lista links para exercícios |
| `subject` | Matéria apresentada na interface |
| `contentSelector` | Contêiner principal do conteúdo |
| `headingSelector` | Títulos `Questão N` ou `Exercício N` |
| `removeSelector` | Respostas, anúncios e controles a remover |
| `stopBeforeSelector` | Interrompe a questão antes de um bloco, por exemplo o contêiner do gabarito |
| `stopAfterSelector` | Encerra a questão após um bloco que contém todo o enunciado e alternativas |
| `version` | Versão das regras, devolvida com os resultados |
| `discovery` | Perfil opcional de aliases, capítulos e alternativas; detalhes abaixo |

1. Confira os termos e o robots.txt da fonte. Não configure sites que exigem autenticação ou contorno de bloqueios.
2. Identifique um índice com links visíveis no HTML; o crawler não executa JavaScript.
3. Inspecione uma página simples, uma questão com imagem e uma com gabarito dentro de um componente interativo.
4. Configure os seletores e crie uma fixture com texto próprio que reproduza o HTML. Cubra no teste a exclusão do gabarito e de anúncios.
5. Aumente `version`, execute `mvnw test` e faça uma busca real pontual.
6. Confira origem, enunciados incompletos, fórmulas e avisos. Publique um commit que explique a mudança observada no site.

O parser inicial exige títulos de questão numerados. Sites com outra organização precisam de um novo adaptador de extração. PDFs digitais usam o extrator visual descrito em `pdf-import.md`; páginas com renderização obrigatória por JavaScript não são suportadas. Imagens são preservadas no HTML e incorporadas durante a exportação PDF; o CDN também precisa permitir coleta no robots.txt.

Ao adicionar uma fonte, teste figuras, imagens de fórmula, MathML/SVG e alternativas. Confira `mediaIssues` e gere um PDF para inspeção visual. Não amplie a lista de tags, atributos ou hosts apenas para contornar um erro: cada recurso novo precisa de tratamento e teste. A versão atual do Toda Matéria é `3`, incluindo preservação de mídia e estrutura.


## Adaptadores adicionais

Brasil Escola usa `.questao-header` e alternativas em `.questao-opcao-btn`: apenas esses botões viram blocos de texto antes da remoção dos controles. Gabarito, feedback e ações são excluídos. Mundo Educação usa `.question .title-exerc` e encerra a extração em `.exerc-questoes`. Ambos usam versão `1` e têm fixtures próprias; nenhuma execução de JavaScript remoto é necessária.

## Python e Direito

- **Python Brasil / Dunossauro:** títulos `h4` em `article.md-content__inner`. Descobre capítulos por links do artigo, inclusive URLs sem a palavra exercício. Para antes de soluções em abas, editores Pyodide e admonitions; mantém código e fórmulas do enunciado.
- **Quiz Social:** questões da página pública de Direito Constitucional, com `article > h3` e alternativas `article > ol`. O marcador de resposta encerra o conteúdo extraído.
- **Nominato:** blocos `article.q > .q-topo`, alternativas `ol.q-alts` e parada antes de `details`, que contém o gabarito. Classes que indicam a alternativa correta não são preservadas.

O perfil opcional `discovery` contém:

| Campo | Uso |
| --- | --- |
| `subjectAliases` | Matérias equivalentes, como Programação para a fonte Python |
| `broadTopics` | Consultas gerais autorizadas a percorrer capítulos, como Python ou OAB |
| `topicAliases` | Termos normalizados para títulos do catálogo, como variaveis → estrutura sequencial |
| `linkSelector` | Links de capítulos/disciplinas que podem ser descobertos |
| `optionListSelector` | Listas cujos itens viram alternativas A), B), C), sem duplicar a numeração |

Para tópicos específicos, o título da página deve corresponder ao assunto antes de extrair o índice.
Entre links correspondentes, priorizam-se os mais específicos. Não substitua um capítulo indisponível
por outro assunto: a ausência de cobertura deve continuar explícita. Direito Administrativo, por
exemplo, não deve retornar questões constitucionais quando sua página responde 403.
