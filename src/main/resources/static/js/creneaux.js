// Les dates du calendrier sont locales, comme les champs datetime-local.
document.querySelectorAll("[data-jour]").forEach(lien => {
  lien.addEventListener("click", () => {
    const jour = lien.dataset.jour;
    const debut = document.getElementById("debut");
    debut.value = jour + "T09:00";
    document.getElementById("fin").value = jour + "T10:00";
    debut.focus();
  });
});
