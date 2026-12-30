import { useCallback, useEffect, useSyncExternalStore } from 'react';
import { PT_SCREENS } from './i18n.screens';

/*
 * Portuguese and English. The English text is the key, so a text without a translation still
 * reads well. The first visit follows the browser; a choice made with the toggle is remembered.
 * Shared components translate what screens pass them; screen texts are in i18n.screens.ts.
 */

export type Language = 'pt' | 'en';

export const LANGUAGE_STORAGE_KEY = 'pitscc.language';

const PT = {
  // Menu and top bar
  Tickets: 'Tickets',
  Knowledge: 'Soluções',
  Reports: 'Relatórios',
  Import: 'Importar',
  Settings: 'Definições',
  List: 'Lista',
  Reopened: 'Reabertos',
  Dashboard: 'Painel',
  Analytics: 'Análise',
  Section: 'Secção',
  Main: 'Principal',
  'Skip to main content': 'Saltar para o conteúdo',
  'Hide navigation': 'Esconder o menu',
  'Show navigation': 'Mostrar o menu',
  'Search tickets': 'Pesquisar tickets',
  'Search here': 'Pesquisar',
  'Quick register': 'Registo rápido',
  'Switch to night theme': 'Mudar para o tema noite',
  'Switch to day theme': 'Mudar para o tema dia',
  'Change password': 'Mudar a palavra-passe',
  'Sign out': 'Terminar sessão',
  // Sign-in
  'Sign in': 'Entrar',
  'Signing in…': 'A entrar…',
  Username: 'Utilizador',
  Password: 'Palavra-passe',
  'Sign-in failed. Check your username and password. After 5 failed attempts the account is locked for 15 minutes.':
    'Não foi possível entrar. Verifica o utilizador e a palavra-passe. Após 5 tentativas falhadas a conta fica bloqueada durante 15 minutos.',
  'Sign-in failed. Try again.': 'Não foi possível entrar. Tenta de novo.',
  // Ticket list
  'Every ticket you track.': 'Todos os tickets que acompanhas.',
  'Register ticket': 'Registar ticket',
  Favorite: 'Favorito',
  Subject: 'Assunto',
  Status: 'Estado',
  Priority: 'Prioridade',
  Received: 'Recebido',
  Category: 'Categoria',
  Reference: 'Referência',
  Details: 'Detalhes',
  'Show details of': 'Ver detalhes de',
  'Close details': 'Fechar detalhes',
  'Open the ticket': 'Abrir o ticket',
  Filters: 'Filtros',
  'More filters': 'Mais filtros',
  'Filter tickets': 'Filtrar tickets',
  Search: 'Pesquisar',
  'Reference or subject': 'Referência ou assunto',
  'All categories': 'Todas as categorias',
  'Sort by': 'Ordenar por',
  'Sort direction': 'Sentido da ordenação',
  Updated: 'Actualizado',
  'Newest first': 'Mais recente primeiro',
  'Oldest first': 'Mais antigo primeiro',
  Descending: 'Decrescente',
  Ascending: 'Crescente',
  'Favorites only': 'Só favoritos',
  'Include archived': 'Incluir arquivados',
  'Clear filters': 'Limpar filtros',
  'No tickets yet': 'Ainda não há tickets',
  'No tickets match these filters': 'Nenhum ticket corresponde aos filtros',
  'Change or clear the filters to see more tickets.': 'Muda ou limpa os filtros para ver mais.',
  'Register the first ticket you received from EasyVista.':
    'Regista o primeiro ticket recebido do EasyVista.',
  'The tickets could not be loaded.': 'Não foi possível carregar os tickets.',
  Pagination: 'Paginação',
  Previous: 'Anterior',
  Next: 'Seguinte',
  Page: 'Página',
  of: 'de',
  ticket: 'ticket',
  tickets: 'tickets',
  // Status and priority
  New: 'Novo',
  'To do': 'Por fazer',
  'In progress': 'Em curso',
  Waiting: 'Em espera',
  Resolved: 'Resolvido',
  Archived: 'Arquivado',
  Critical: 'Crítica',
  High: 'Alta',
  Medium: 'Média',
  Low: 'Baixa',
  'Very low': 'Muito baixa',
  // Notifications
  Notifications: 'Notificações',
  'unread notifications': 'notificações não lidas',
  'Mark all as read': 'Marcar tudo como lido',
  'No notifications yet': 'Ainda não há notificações',
  'You will see alerts here when tickets arrive or SLA deadlines approach.':
    'Verás aqui alertas quando chegarem tickets ou se aproximarem prazos de SLA.',
  'Notifications could not be loaded.': 'Não foi possível carregar as notificações.',
  Close: 'Fechar',
  Loading: 'A carregar',
} as const;

const DICTIONARY: Readonly<Record<string, string>> = { ...PT_SCREENS, ...PT };

const listeners = new Set<() => void>();
let chosen: Language | null = null;

function initialLanguage(): Language {
  const stored = window.localStorage.getItem(LANGUAGE_STORAGE_KEY);
  if (stored === 'pt' || stored === 'en') return stored;
  return window.navigator.language.toLowerCase().startsWith('pt') ? 'pt' : 'en';
}

export function currentLanguage(): Language {
  return chosen ?? initialLanguage();
}

export function setLanguage(language: Language): void {
  chosen = language;
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  listeners.forEach((listener) => listener());
}

/** Forgets the choice held in memory; for tests. */
export function resetLanguage(): void {
  chosen = null;
  window.localStorage.removeItem(LANGUAGE_STORAGE_KEY);
  listeners.forEach((listener) => listener());
}

export function translate(text: string, language: Language): string {
  return language === 'pt' ? (DICTIONARY[text] ?? text) : text;
}

/**
 * The current language's text, without subscribing to it: for screen contents, which the shell
 * mounts again when the language changes.
 */
export function tr(text: string): string {
  return translate(text, currentLanguage());
}

const subscribe = (listener: () => void) => {
  listeners.add(listener);
  return () => void listeners.delete(listener);
};

export function useLanguage(): Language {
  const language = useSyncExternalStore(subscribe, currentLanguage);
  useEffect(() => {
    document.documentElement.lang = language;
  }, [language]);
  return language;
}

/** `t('Sign in')` gives the text in the current language. */
export function useT(): (text: string) => string {
  const language = useLanguage();
  return useCallback((text: string) => translate(text, language), [language]);
}
