import type { Language } from '../institutional/content';

const translations: Record<Exclude<Language, 'en'>, Record<string, string>> = {
  pt: {
    Home: 'Página inicial',
    Language: 'Idioma',
    'EUROPEAN OPERATIONS PLATFORM': 'PLATAFORMA EUROPEIA DE OPERAÇÕES',
    'INTELLIGENT TRANSPORT SOLUTIONS': 'SOLUÇÕES INTELIGENTES DE TRANSPORTE',
    'Intelligence in motion.': 'Inteligência em movimento.',
    'One platform. Connected logistics operations.':
      'Uma plataforma. Operações logísticas conectadas.',
    'AUTHORIZED PERSONNEL': 'ACESSO AUTORIZADO',
    'Secure Workspace': 'Área Segura',
    'Sign in to your operational environment.': 'Entre no seu ambiente operacional.',
    'Email address': 'Endereço de e-mail',
    Password: 'Senha',
    'Enter your password': 'Digite sua senha',
    'Show password': 'Mostrar senha',
    'Hide password': 'Ocultar senha',
    Show: 'Mostrar',
    Hide: 'Ocultar',
    'Please wait...': 'Aguarde...',
    'Sign in to workspace': 'Entrar na Área Segura',
    'Secure authentication': 'Autenticação segura',
    'Authenticated session': 'Sessão autenticada',
    'Sign out': 'Sair',
    'End previous session': 'Encerrar sessão anterior',
    'Session unavailable. Sign in again or explicitly end the previous session.':
      'Sessão indisponível. Entre novamente ou encerre explicitamente a sessão anterior.',
    'The operational dashboard is under development.':
      'O painel operacional está em desenvolvimento.',
    'Explore Live Demo': 'Explorar Demonstração',
    'The isolated demonstration environment is not available yet.':
      'O ambiente isolado de demonstração ainda não está disponível.',
    'Invalid email or password.': 'E-mail ou senha inválidos.',
    'Please check your email and password.': 'Verifique seu e-mail e sua senha.',
    'Security verification failed. Please sign in again.':
      'A verificação de segurança falhou. Entre novamente.',
    'Too many requests. Please try again later.':
      'Muitas solicitações. Tente novamente mais tarde.',
    'The authentication service could not be reached. Please try again manually.':
      'Não foi possível acessar o serviço de autenticação. Tente novamente manualmente.',
    'Authentication could not be completed securely.':
      'Não foi possível concluir a autenticação com segurança.',
    'Secure authentication is unavailable. Please try again manually.':
      'A autenticação segura está indisponível. Tente novamente manualmente.',
    'Server sign-out was not confirmed. Please sign out again.':
      'O encerramento da sessão no servidor não foi confirmado. Tente sair novamente.',
    'Fleet / Dispatch / Tracking / Finance': 'Frota / Despacho / Rastreamento / Finanças',
  },
  es: {
    Home: 'Inicio',
    Language: 'Idioma',
    'EUROPEAN OPERATIONS PLATFORM': 'PLATAFORMA EUROPEA DE OPERACIONES',
    'INTELLIGENT TRANSPORT SOLUTIONS': 'SOLUCIONES INTELIGENTES DE TRANSPORTE',
    'Intelligence in motion.': 'Inteligencia en movimiento.',
    'One platform. Connected logistics operations.':
      'Una plataforma. Operaciones logísticas conectadas.',
    'AUTHORIZED PERSONNEL': 'ACCESO AUTORIZADO',
    'Secure Workspace': 'Área segura',
    'Sign in to your operational environment.': 'Accede a tu entorno operativo.',
    'Email address': 'Correo electrónico',
    Password: 'Contraseña',
    'Enter your password': 'Introduce tu contraseña',
    'Show password': 'Mostrar contraseña',
    'Hide password': 'Ocultar contraseña',
    Show: 'Mostrar',
    Hide: 'Ocultar',
    'Please wait...': 'Espera...',
    'Sign in to workspace': 'Acceder al área segura',
    'Secure authentication': 'Autenticación segura',
    'Authenticated session': 'Sesión autenticada',
    'Sign out': 'Cerrar sesión',
    'End previous session': 'Finalizar sesión anterior',
    'Session unavailable. Sign in again or explicitly end the previous session.':
      'Sesión no disponible. Inicia sesión de nuevo o finaliza explícitamente la sesión anterior.',
    'The operational dashboard is under development.': 'El panel operativo está en desarrollo.',
    'Explore Live Demo': 'Explorar demostración',
    'The isolated demonstration environment is not available yet.':
      'El entorno aislado de demostración aún no está disponible.',
    'Invalid email or password.': 'Correo electrónico o contraseña incorrectos.',
    'Please check your email and password.': 'Comprueba tu correo electrónico y contraseña.',
    'Security verification failed. Please sign in again.':
      'La verificación de seguridad falló. Inicia sesión de nuevo.',
    'Too many requests. Please try again later.': 'Demasiadas solicitudes. Inténtalo más tarde.',
    'The authentication service could not be reached. Please try again manually.':
      'No se pudo acceder al servicio de autenticación. Inténtalo de nuevo manualmente.',
    'Authentication could not be completed securely.':
      'No se pudo completar la autenticación de forma segura.',
    'Secure authentication is unavailable. Please try again manually.':
      'La autenticación segura no está disponible. Inténtalo de nuevo manualmente.',
    'Server sign-out was not confirmed. Please sign out again.':
      'El cierre de sesión en el servidor no fue confirmado. Intenta cerrar sesión de nuevo.',
    'Fleet / Dispatch / Tracking / Finance': 'Flota / Despacho / Seguimiento / Finanzas',
  },
};

export function workspaceText(language: Language, text: string): string {
  if (language === 'en') return text;

  return Object.prototype.hasOwnProperty.call(translations[language], text)
    ? (translations[language][text] ?? text)
    : text;
}
