export const subjects = ['Matemática', 'Português', 'Ciências', 'História', 'Geografia'] as const;
export type Subject = typeof subjects[number];
export type Question = { id: string; subject: Subject; topic: string; prompt: string };

const aliases: Record<Subject, string[]> = {
  Matemática: ['matematica', 'mat'],
  Português: ['portugues', 'lingua portuguesa', 'redacao', 'gramatica'],
  Ciências: ['ciencias', 'ciencia', 'biologia'],
  História: ['historia', 'hist'],
  Geografia: ['geografia', 'geo'],
};

const bank: Omit<Question, 'id'>[] = [
  { subject: 'Matemática', topic: 'Frações', prompt: 'Uma receita pede 3/4 de xícara de leite. Quanto leite será necessário para fazer duas receitas?' },
  { subject: 'Matemática', topic: 'Frações', prompt: 'Transforme 7/4 em número misto e represente o resultado com um desenho.' },
  { subject: 'Matemática', topic: 'Frações', prompt: 'Rafa percorreu 2/5 de uma trilha pela manhã e 1/4 à tarde. Que fração da trilha ainda falta percorrer?' },
  { subject: 'Matemática', topic: 'Frações', prompt: 'Coloque em ordem crescente: 1/2, 3/8, 5/6 e 2/3. Explique como comparou as frações.' },
  { subject: 'Matemática', topic: 'Porcentagem', prompt: 'Um livro de R$ 80 recebeu desconto de 15%. Qual é o preço final?' },
  { subject: 'Matemática', topic: 'Porcentagem', prompt: 'Uma turma tem 30 estudantes. Se 60% entregaram a atividade, quantas entregas foram feitas?' },
  { subject: 'Matemática', topic: 'Porcentagem', prompt: 'O preço de um lanche passou de R$ 20 para R$ 23. Qual foi o aumento percentual?' },
  { subject: 'Matemática', topic: 'Equações do 1º grau', prompt: 'Resolva a equação 3x + 7 = 22 e verifique a resposta substituindo o valor de x.' },
  { subject: 'Matemática', topic: 'Equações do 1º grau', prompt: 'O dobro de um número somado a 9 resulta em 31. Que número é esse? Monte a equação.' },
  { subject: 'Português', topic: 'Interpretação de texto', prompt: 'Leia: “Bia colocou o guarda-chuva na mochila ao olhar pela janela.” O que podemos inferir sobre o tempo? Justifique com pistas da frase.' },
  { subject: 'Português', topic: 'Interpretação de texto', prompt: 'Leia: “O portão rangia, mas ninguém se mexeu.” Que sensação a frase pode provocar? Explique quais palavras contribuíram para isso.' },
  { subject: 'Português', topic: 'Pontuação', prompt: 'Pontue a frase “Marina você pode fechar a porta” e explique a função da vírgula.' },
  { subject: 'Português', topic: 'Pontuação', prompt: 'Escreva duas versões da mesma frase usando ponto final e ponto de interrogação. Explique a mudança de intenção.' },
  { subject: 'Português', topic: 'Substantivos', prompt: 'Sublinhe os substantivos da frase “A menina levou o cachorro ao parque da cidade” e classifique cada um em comum ou próprio.' },
  { subject: 'Ciências', topic: 'Ciclo da água', prompt: 'Por que uma poça diminui ao longo de um dia de sol? Identifique a mudança de estado envolvida.' },
  { subject: 'Ciências', topic: 'Ciclo da água', prompt: 'Descreva como a água de um rio pode chegar até uma nuvem e voltar à superfície.' },
  { subject: 'Ciências', topic: 'Ecossistemas', prompt: 'Em uma cadeia alimentar com capim, gafanhoto e sapo, identifique o produtor e os consumidores.' },
  { subject: 'Ciências', topic: 'Ecossistemas', prompt: 'Explique como a redução de insetos polinizadores pode afetar as plantas de uma região.' },
  { subject: 'Ciências', topic: 'Sistema solar', prompt: 'Por que temos dia e noite? Explique usando o movimento de rotação da Terra.' },
  { subject: 'História', topic: 'Brasil colonial', prompt: 'Cite dois produtos explorados pelos portugueses no Brasil colonial e explique por que eram valiosos na Europa.' },
  { subject: 'História', topic: 'Brasil colonial', prompt: 'Quem eram os povos que já viviam no território antes de 1500? Cite uma contribuição deles para a cultura brasileira.' },
  { subject: 'História', topic: 'Independência do Brasil', prompt: 'Em que ano o Brasil declarou independência de Portugal? Explique um motivo que levou a esse acontecimento.' },
  { subject: 'Geografia', topic: 'Relevo', prompt: 'Diferencie planalto, planície e depressão. Dê um exemplo de cada no Brasil.' },
  { subject: 'Geografia', topic: 'Regiões do Brasil', prompt: 'Quais são as cinco regiões do Brasil? Escolha uma e descreva duas características dela.' },
  { subject: 'Geografia', topic: 'Regiões do Brasil', prompt: 'Em qual região fica a Bahia? Cite dois estados vizinhos.' },
];

export const questions: Question[] = bank.map((question, index) => ({ ...question, id: String(index + 1) }));

export const normalize = (value: string) => value.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim();

const stopwords = new Set(['de', 'da', 'do', 'das', 'dos', 'e', 'sobre', 'com', 'para', 'em', 'no', 'na', 'os', 'as', 'um', 'uma']);

export function findSubject(input: string): Subject | null {
  const query = normalize(input);
  if (query.length < 3) return null;
  return subjects.find(subject => aliases[subject].some(alias => alias.startsWith(query) || query.startsWith(alias.slice(0, 4)))) ?? null;
}

export function topicsFor(subject: Subject) {
  return [...new Set(questions.filter(question => question.subject === subject).map(question => question.topic))];
}

export function searchQuestions(subjectInput: string, term: string) {
  const subject = findSubject(subjectInput);
  if (!subject) return { subject, results: [] as Question[] };
  const stems = normalize(term).split(/[^a-z0-9º]+/).filter(word => word.length > 1 && !stopwords.has(word))
    .map(word => word.length < 4 ? word : word.slice(0, Math.max(4, word.length - 2)));
  const results = questions.filter(question => {
    if (question.subject !== subject) return false;
    const words = normalize(`${question.topic} ${question.prompt}`).split(/[^a-z0-9º]+/);
    return stems.length > 0 && stems.every(stem => words.some(word => word.startsWith(stem)));
  });
  return { subject, results };
}
