$env:Path = [System.Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [System.Environment]::GetEnvironmentVariable('Path','User')
git commit -m "Initial commit - Family App"
git branch -M main
git push -u origin main
