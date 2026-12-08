import type { ReactNode } from 'react';
import './styles.css';

export const metadata = { title: 'Mundi | Exercícios em segundos', description: 'Digite a matéria e o assunto e receba uma lista de exercícios pronta para imprimir.' };

export default function Layout({ children }: { children: ReactNode }) {
  return <html lang="pt-BR"><body>{children}</body></html>;
}
