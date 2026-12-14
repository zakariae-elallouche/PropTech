'use strict';

document.addEventListener('DOMContentLoaded', () => {
  if (typeof Chart === 'undefined') {
    return;
  }

  Chart.defaults.color = '#4A3A32';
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
              backgroundColor: '#D4A46A',
              borderRadius: 7,
              maxBarThickness: 28
            },
            {
              label: 'Revenus confirmés (MAD)',
              data: series.map(s => Number(s.revenusConfirmes || 0)),
              backgroundColor: '#2E7D54',
              borderRadius: 7,
              maxBarThickness: 28
            },
            {
              label: 'Impayés (MAD)',
              data: series.map(s => Number(s.impayes || 0)),
              backgroundColor: '#C4515C',
              borderRadius: 7,
              maxBarThickness: 28
            },
            {
              label: 'Coûts interventions (MAD)',
              data: series.map(s => Number(s.coutInterventions || 0)),
              backgroundColor: '#6B232C',
              borderRadius: 7,
              maxBarThickness: 28
            }
          ]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: {
            legend: {
              position: 'bottom',
              labels: {
                usePointStyle: true,
                pointStyle: 'circle',
                padding: 16
              }
            }
          },
          scales: {
            y: {
              beginAtZero: true,
              border: { display: false },
              grid: { color: '#EFE6DA' }
            },
            x: {
              border: { display: false },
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
          labels: ['Biens occupés', 'Biens vacants'],
          datasets: [{
            data: [occupes, vacants],
            backgroundColor: ['#6B232C', '#E8D8C3'],
            borderColor: ['#FFFCF8', '#FFFCF8'],
            borderWidth: 2
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          cutout: '70%',
          plugins: {
            legend: {
              position: 'bottom',
              labels: {
                usePointStyle: true,
                pointStyle: 'circle',
                padding: 16
              }
            }
          }
        }
      });
    }
  }
});
