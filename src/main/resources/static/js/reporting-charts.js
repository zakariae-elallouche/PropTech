'use strict';

document.addEventListener('DOMContentLoaded', () => {
  if (typeof Chart === 'undefined') {
    return;
  }

  Chart.defaults.color = '#342923';
  Chart.defaults.font.family = "'Segoe UI', system-ui, -apple-system, sans-serif";

  const mensuelCanvas = document.getElementById('chart-finances-mensuelles');
  if (mensuelCanvas && Array.isArray(window.proptechSeriesMensuelles)) {
    const series = window.proptechSeriesMensuelles;
    if (series.length > 0) {
      new Chart(mensuelCanvas, {
        type: 'bar',
        data: {
          labels: series.map(s => s.mois),
          datasets: [
            {
              label: 'Loyers attendus (MAD)',
              data: series.map(s => Number(s.loyersAttendus || 0)),
              backgroundColor: '#C9975B',
              borderRadius: 6
            },
            {
              label: 'Revenus confirmes (MAD)',
              data: series.map(s => Number(s.revenusConfirmes || 0)),
              backgroundColor: '#276446',
              borderRadius: 6
            },
            {
              label: 'Impayes (MAD)',
              data: series.map(s => Number(s.impayes || 0)),
              backgroundColor: '#B7414E',
              borderRadius: 6
            },
            {
              label: 'Couts interventions (MAD)',
              data: series.map(s => Number(s.coutInterventions || 0)),
              backgroundColor: '#5D1C25',
              borderRadius: 6
            }
          ]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: {
            legend: { position: 'bottom' }
          },
          scales: {
            y: {
              beginAtZero: true,
              grid: { color: '#e8dcc6' }
            },
            x: {
              grid: { display: false }
            }
          }
        }
      });
    }
  }

  const occupationCanvas = document.getElementById('chart-occupation');
  if (occupationCanvas && window.proptechOccupation) {
    const { occupes, vacants } = window.proptechOccupation;
    if ((occupes + vacants) > 0) {
      new Chart(occupationCanvas, {
        type: 'doughnut',
        data: {
          labels: ['Biens occupes', 'Biens vacants'],
          datasets: [{
            data: [occupes, vacants],
            backgroundColor: ['#722F37', '#E8DCC6'],
            borderColor: ['#54212a', '#B7A89A'],
            borderWidth: 1.5
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          cutout: '64%',
          plugins: {
            legend: { position: 'bottom' }
          }
        }
      });
    }
  }
});
