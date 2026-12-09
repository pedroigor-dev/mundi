export type Language = 'pt-BR' | 'en-US';

const pt = {
  home: 'Mundi, voltar ao início',
  title: 'Ferramenta para buscar exercícios de forma rápida e eficiente',
  subject: 'Matéria:', topic: 'Exercícios sobre:',
  subjectExample: 'Ex.: Matemática', topicExample: 'Ex.: sistema solar',
  required: 'Preencha a matéria e o assunto.',
  searching: 'Buscando…', search: 'Buscar exercícios',
  startupHint: 'O primeiro acesso após uma pausa pode levar alguns minutos para iniciar os serviços. Aguarde nesta página.',
  exercise: 'exercício', exercises: 'exercícios',
  subjectHint: 'Digite qualquer área de estudo. As sugestões são apenas exemplos.',
  webTitle: 'Páginas encontradas na web',
  webOnly: 'Encontramos páginas para consulta, mas não foi possível separar questões para o caderno. Você pode acessar as fontes abaixo.',
  webNote: 'Os links abaixo não são contados como exercícios nem incluídos no PDF. Abra a fonte para consultar conteúdos que não puderam ser extraídos.',
  webProvider: 'Busca por',
  webExtracted: 'Questões extraídas', webUnrecognized: 'Consulte o conteúdo na fonte',
  webUnavailable: 'Coleta indisponível; abrir fonte', webLink: 'Abrir página',
  removedAll: 'Você removeu todos os exercícios desta lista. Faça uma nova busca para selecionar outras questões.',
  empty: 'Nenhum exercício encontrado nos índices consultados. A busca não cobre toda a internet. Confira os avisos abaixo ou tente outro assunto.',
  page: 'página consultada', pages: 'páginas consultadas',
  review: 'Confira os enunciados antes de usar em aula.', warnings: 'Avisos da busca',
  source: 'Fonte:', remove: 'Remover exercício',
  preparing: 'Preparando o caderno e incorporando imagens e fórmulas…',
  newSearch: 'Nova busca', preparingPdf: 'Preparando PDF…', pdf: 'Baixar caderno PDF',
  translating: 'Traduzindo as questões…',
  translationNote: 'Tradução automática: revise os termos técnicos. Fórmulas e textos dentro das imagens permanecem no original.',
  searchError: 'Não foi possível concluir a busca. Tente novamente.',
  pdfError: 'Não foi possível gerar o PDF. Tente novamente.',
  translateError: 'Não foi possível traduzir agora. O original foi mantido. Tente novamente em instantes.',
  report: 'Reportar problema nesta busca',
  reportNote: 'Abre um relato no GitHub para você revisar antes de enviar. O relato será público; não inclua dados pessoais.',
};

const en: typeof pt = {
  home: 'Mundi, back to home', title: 'Find practice questions quickly and easily',
  subject: 'Subject:', topic: 'Questions about:',
  subjectExample: 'E.g. Science', topicExample: 'E.g. solar system',
  required: 'Enter a subject and a topic.', searching: 'Searching…', search: 'Find questions',
  startupHint: 'The first request after inactivity may take a few minutes while services start. Please stay on this page.',
  exercise: 'question', exercises: 'questions',
  subjectHint: 'Enter any field of study. Suggestions are just examples.',
  webTitle: 'Pages found on the web',
  webOnly: 'We found pages to explore, but could not extract questions for the booklet. You can open the sources below.',
  webNote: 'These links are not counted as questions or included in the PDF. Open the source for content that could not be extracted.',
  webProvider: 'Search by',
  webExtracted: 'Questions extracted', webUnrecognized: 'Read the content at its source',
  webUnavailable: 'Collection unavailable; open source', webLink: 'Open page',
  removedAll: 'You removed every question from this list. Start a new search to select more questions.',
  empty: 'No questions were found in the indexes searched. The search does not cover the entire internet. Check the notices below or try another topic.',
  page: 'page visited', pages: 'pages visited', review: 'Review the questions before classroom use.',
  warnings: 'Search notices', source: 'Source:', remove: 'Remove question',
  preparing: 'Preparing your booklet and embedding images and formulas…',
  newSearch: 'New search', preparingPdf: 'Preparing PDF…', pdf: 'Download PDF booklet',
  translating: 'Translating questions…',
  translationNote: 'Automatically translated: review technical terms. Formulas and text within images remain in their original language.',
  searchError: 'The search could not be completed. Please try again shortly.',
  pdfError: 'The PDF could not be created. Retry or remove questions with unavailable images.',
  translateError: 'Translation is unavailable. The original has been preserved. Please try again shortly.',
  report: 'Report a problem with this search',
  reportNote: 'Opens a GitHub report for you to review before submitting. Reports are public; do not include personal information.',
};

export const messages = { 'pt-BR': pt, 'en-US': en };
const subjectNames: Record<string, string> = {
  Python: 'Python', Direito: 'Law',
  Matemática: 'Mathematics', Português: 'Portuguese', Ciências: 'Science', Biologia: 'Biology',
  História: 'History', Geografia: 'Geography', Física: 'Physics', Química: 'Chemistry',
  Literatura: 'Literature', Redação: 'Writing', Inglês: 'English', Sociologia: 'Sociology', Filosofia: 'Philosophy',
};
export function subjectLabel(subject: string, language: Language) {
  return language === 'en-US' ? subjectNames[subject] ?? subject : subject;
}
