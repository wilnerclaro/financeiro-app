import { Translation } from 'primeng/api';
import { MESES_CURTOS, MESES_LONGOS } from '../../shared/util/formatacao';

export const traducaoPrimeNG: Translation = {
  dayNames: ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'],
  dayNamesShort: ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sáb'],
  dayNamesMin: ['D', 'S', 'T', 'Q', 'Q', 'S', 'S'],
  monthNames: MESES_LONGOS,
  monthNamesShort: MESES_CURTOS,
  dateFormat: 'dd/mm/yy',
  firstDayOfWeek: 0,
  today: 'Hoje',
  clear: 'Limpar',
  weekHeader: 'Sem',
  chooseYear: 'Escolher ano',
  chooseMonth: 'Escolher mês',
  chooseDate: 'Escolher data',
  prevDecade: 'Década anterior',
  nextDecade: 'Próxima década',
  prevYear: 'Ano anterior',
  nextYear: 'Próximo ano',
  prevMonth: 'Mês anterior',
  nextMonth: 'Próximo mês',
  emptyMessage: 'Nada encontrado',
  emptyFilterMessage: 'Nada encontrado',
};
